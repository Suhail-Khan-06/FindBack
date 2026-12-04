# Benchmarks

All numbers on this page come from `PerformanceBenchmarkTest`. The raw outputs, including every query plan,
are committed in `docs/results/`:

| File | Run |
|---|---|
| [`benchmark-before-v7.md`](results/benchmark-before-v7.md) | Baseline: exact counts, original browse index |
| [`benchmark-v7-cap-all-queries.md`](results/benchmark-v7-cap-all-queries.md) | First fix attempt: V7 indexes, every count capped (regressed keyword search) |
| [`benchmark-results.md`](results/benchmark-results.md) | **Current**: V7 indexes, capped counts only for keyword-free queries |

```bash
cd backend && ./mvnw test -Dtest=PerformanceBenchmarkTest -DexcludedTestGroups=none
# → target/benchmarks/benchmark-results.md
```

## Methodology

| Aspect | Choice |
|---|---|
| Machine | Windows 11 laptop, 20 hardware threads, JDK 21.0.6. PostgreSQL 17.12 (embedded binaries) on the **same machine**, so there is no network latency. |
| Data | Deterministic generator (fixed seeds 20261204/20261205): 9 categories, 8 colours, brands, 17 locations, occurrence times spread over 120 days, ~85% active, 50/50 lost/found, 40 owners. Phase 1: **10,000 reports**. Phase 2: the same generator adds rows up to **100,000**. `ANALYZE` after each load. |
| Timing | Per case: 30 warm-up iterations, then 300 timed iterations, single thread, `System.nanoTime`. p50/p95/p99/max reported. |
| Search (repository) | `ReportSearchRepository.search`: the count query plus the id page query (12 rows). This is the database cost of one browse request. |
| Search (HTTP) | `GET /api/reports` through MockMvc: security filter chain, validation, entity loading, JSON. No network or servlet-container overhead. |
| Matching | `MatchingService.matchesFor` for 100 different active lost reports in rotation: candidate SQL, scoring, ranking, DTO mapping. |
| Query plans | `EXPLAIN (ANALYZE, BUFFERS)` with the plan PostgreSQL chose. Nothing is forced. |
| Concurrency | 30 rounds. In each round 8 different users claim one item, then 8 threads (released together by a `CyclicBarrier`) approve all 8 claims at once. The database is checked after every round. |

**What these numbers are not:** production capacity, multi-user throughput, or latency over a network. They are
machine-specific and only comparable with runs on the same machine. Run-to-run noise is real: matching code
that did not change measured 23.2, 17.7 and 17.8 ms p50 at 10k across three runs, so only differences well
beyond ~30% are treated as meaningful below.

## Results (current code)

### Search latency, repository level (ms)

| Query | 10k p50 | 10k p95 | 100k p50 | 100k p95 |
|---|---|---|---|---|
| Browse newest, all types, page 1 | 1.15 | 2.16 | 0.92 | 1.78 |
| Browse found, page 20 | 1.23 | 1.68 | 1.36 | 2.63 |
| Keyword "blue backpack" (relevance) | 8.32 | 11.05 | 7.69 | 13.15 |
| Keyword prefix "earb" | 5.10 | 8.76 | 4.81 | 6.72 |
| Category Electronics + Accessories | 4.40 | 6.39 | 4.41 | 8.25 |
| Location + last 14 days | 1.11 | 2.01 | 8.86 | 14.71 |
| All filters combined | 1.19 | 1.68 | 5.77 | 10.91 |

At 10× the data, every search stays under 10 ms p50.

### Search through the HTTP stack, 10k reports (ms)

| Request | p50 | p95 |
|---|---|---|
| `GET /api/reports?size=12` | 10.45 | 14.21 |
| `GET /api/reports?q=black+wallet&sort=RELEVANCE` | 15.12 | 19.52 |
| `GET /api/reports?type=LOST&category=ELECTRONICS&category=BAGS` | 10.00 | 16.30 |

The roughly 9 ms above the repository numbers is security filters, entity loading for 12 rows, and JSON
serialisation.

### Matching (ms)

| Data | Time-window candidates (before category filter) | p50 | p95 | p99 |
|---|---|---|---|---|
| 10k reports | ~964 | 17.77 | 38.27 | 45.50 |
| 100k reports | ~9,448 | 111.44 | 314.36 | 348.71 |

Matching grows roughly linearly with the candidates in the time window, as expected from scoring every
candidate. At realistic campus volumes (hundreds of active reports a month) a request scores well under a
thousand candidates. At 100k the next step would be a tighter SQL prefilter (for example a full-text
pre-ranking or location zone) before scoring, not caching.

### Concurrent approval

| Rounds | Exactly one approval | Rejected attempts | Anomalies | p50 round | p95 round |
|---|---|---|---|---|---|
| 30 | **30** | 210 (`409 ALREADY_APPROVED`) | **0** | 30.12 ms | 58.17 ms |

Every round ended with exactly one APPROVED claim in the database, and all 7 competing approvals were refused.
The round time includes the 8 serialized lock acquisitions.

## What the benchmark changed: V7 browse indexes

The baseline run exposed a scaling problem that tests could not:

| Query at 100k reports | Baseline p50 | Every count capped | **Current** p50 |
|---|---|---|---|
| Browse newest, all types | 76.77 ms | 0.89 ms | **0.92 ms** |
| Browse found, page 20 | 43.09 ms | 1.37 ms | **1.36 ms** |
| Keyword "blue backpack" | 7.27 ms | 12.78 ms | **7.69 ms** |
| Keyword "blue backpack" at 10k | 8.73 ms | 36.64 ms | **8.32 ms** |

**Diagnosis (from the baseline plans):**

1. The page query filters `status IN ('ACTIVE','HANDOVER_PENDING')`. With two status values the
   `(type, status, created_at)` index cannot return rows in `created_at` order. PostgreSQL read all 42,227 public
   found reports and top-N sorted them for every page of 12.
2. The exact `count(*)` for "N items" visited every matching row (85k for unfiltered browse).

**Fix:** migration `V7__browse_indexes.sql` adds partial indexes whose predicate *is* the browse filter:
`(created_at DESC, id DESC) WHERE status IN (…)`, plus the same with a leading `type`. Rows now come out
pre-sorted, and `LIMIT 12` stops after 12 index entries. For queries without a keyword, the count stops at
1,000 (`SELECT count(*) FROM (SELECT 1 … LIMIT 1001)`), the API returns `totalIsLowerBound: true`, and the UI
shows "1,000+ items".

**A regression the benchmark caught:** the first version capped *every* count. With a `LIMIT` inside the count,
the planner expected to find 1,001 keyword matches quickly by walking the new browse index row by row. It
didn't, and keyword search at 10k became 4× slower (8.7 → 36.6 ms). Keyword matches are bounded by the GIN
index, so they are now counted exactly. That path stays a bitmap scan, and the regression is gone.

## Query plans worth knowing (current code)

- **Browse** uses `ix_reports_public_created` / `ix_reports_public_type_created` at both sizes.
- **Keyword search** at 10k rows: PostgreSQL chooses a **sequential scan**. The table is ~400 pages, and a
  scan plus filter costs about 5 ms, less than GIN lookups plus random heap access. At 100k it switches to the
  GIN index `ix_reports_search`. Both are correct planner choices; the benchmark records them instead of
  asserting an index.
- **Category filter with a date range** (one type) walks `ix_reports_public_type_created` in sort order and
  stops after 12 matching rows (about 0.1 ms in the plan), rather than using `ix_reports_category`. The
  benchmark's label "other index path" means exactly that.

## Not benchmarked

- Photo upload and re-encoding (CPU-bound in `ImageIO`; depends on image size).
- Multi-user throughput or load over a network. This would need a deployed environment and a load tool
  (k6, Gatling). It is not run, so no throughput number is claimed.
- Frontend performance beyond bundle size. Production build: initial JS about 65 kB + 82 kB gzip (app +
  React chunk); forms, Zod and admin pages are lazy-loaded.
