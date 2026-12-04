# Matching algorithm

FindBack suggests which **found** reports may be the item described in a **lost** report, and the reverse. The
engine is deterministic and explainable. It uses no machine learning and no LLM: every number in a suggestion can
be traced to a rule in `backend/src/main/java/com/findback/matching/`.

> **The score is a ranking signal, not a probability.** A 0.82 does not mean "82% likely to be yours". It means
> more evidence agrees than for a 0.60. The UI shows the score alongside the reasons, and a human verification
> step (the claim workflow) always decides ownership. Suggestions never approve anything.

## Pipeline

```
lost report ──► candidate query (DB) ──► MatchScorer.score() for each ──► MatchingEngine.suggest()
                type = FOUND                category factor                 threshold ≥ 0.55
                status = ACTIVE             × weighted components           sort: score ↓, time gap ↑, id ↑
                compatible category         + explanation lists             cap: 10
                other owner
                time window
```

1. **Candidate generation in SQL** (`ReportRepository.findMatchCandidates`). Only `ACTIVE` reports of the
   opposite type, in a compatible category, owned by someone else, and within the time window
   (`[-tolerance, +30 days]` relative to the loss) are loaded. The indexed columns `type`, `status`, `category`
   and `occurred_at` keep this bounded as data grows.
2. **Scoring** (`MatchScorer`): a pure function of two reports, unit-tested in isolation.
3. **Ranking** (`MatchingEngine`): stable ordering, threshold, cap.
4. **Persistence and notification** (`MatchingService`): after a report is committed, newly seen pairs above the
   threshold are recorded in `match_suggestions`. The unique constraint `(lost_report_id, found_report_id)`
   guarantees each pair notifies both owners at most once. This runs in its own transaction after commit, so a
   matching failure can never roll back the report.

Suggestions shown in the UI are computed **live** on each request. Editing a report, or a candidate being
returned or closed, updates the list immediately with no stale cache to invalidate.

## Formula

```
score = categoryFactor × (0.35·text + 0.25·location + 0.20·time + 0.20·attributes)
```

Each component lies in `[0, 1]`, so the score does too (rounded to 4 decimals). The weights are compile-time
constants in `MatchingSettings`; windows and the threshold come from `findback.matching.*` configuration.

| Component | Weight | Rule |
|---|---|---|
| Category factor | multiplier | `1.0` for the same category; `0.9` for a related one (Wallets↔ID cards, Electronics↔Accessories, Accessories↔Clothing/Keys). `OTHER` is compatible with everything. Unrelated categories are never candidates. |
| Text | 0.35 | Title + description go through `TextAnalyzer`: NFKD normalisation, lower-casing, tokenising, stop-word and boilerplate removal ("lost", "near", …), light plural stemming, synonym canonicalisation ("earbuds"/"airpods" → "earphone"). The score is the Sørensen–Dice overlap, where tokens of ≥ 5 characters one edit apart count as shared ("walet" ≈ "wallet"), divided by a saturation point of 0.6 and capped at 1. Two people describing the same wallet rarely share more than 60% of their words, so reaching 0.6 already counts as fully similar. |
| Location | 0.25 | `1.0` for the same campus location; otherwise `max(0, 1 − distance / 800 m)` using the straight-line distance between the locations' coordinates in `campus_locations`. Neutral `0.5` if a location has no coordinates (for example "Other / not sure"). |
| Time | 0.20 | Hours from loss to find. Full score within a 6 h grace period (18 h if either report's time of day is unknown), then exponential decay with a 72 h half-life. A find slightly *before* the loss (reporting imprecision, up to 24 h tolerance plus widening) scores between 0.5 and 1. |
| Attributes | 0.20 | `0.6·colour + 0.4·brand`. Colour: same 1.0; related (black/grey, gold/yellow, …) or multicolour 0.5; different 0. Brand, normalised to alphanumerics: equal 1.0; containment or one typo 0.8; different 0. |

**Missing information is neutral (0.5), not negative.** A finder who does not know the brand should not push the
true match down. A real contradiction (a red wallet against a black one) scores 0 for that sub-component.

### Tiers

| Tier | Score | UI label |
|---|---|---|
| STRONG | ≥ 0.75 | "Strong match" |
| POSSIBLE | ≥ 0.55 | "Possible match" |
| (hidden) | < 0.55 | not suggested |

### Explanations

While scoring, the scorer appends human-readable reasons to three lists: **matching** ("Same brand (Hidesign)",
"Nearby locations (Central Library / Academic Block A, ~120 m apart)"), **conflicting** ("Different colour (Red vs
Black)") and **unknown** ("Brand not given on one report"). It also builds a one-sentence summary. The UI shows all
three lists, so a user can see why something was suggested and what argues against it.

### Determinism

- Token sets are iterated in sorted order when pairing fuzzy matches, and each token is used at most once.
- Ties are broken by absolute time gap, then by candidate id.
- No randomness, clock reads or floating-point accumulation order depend on input order.

`MatchingEngineTest` shuffles tied candidates with several random seeds and asserts the order never changes.

## Evaluation

`MatchingEvaluationTest` (tag `evaluation`, run with `./mvnw test -Dtest=MatchingEvaluationTest
-DexcludedTestGroups=none`) scores three **hand-written synthetic** data sets in
`backend/src/test/resources/evaluation/`:

| Data set | Purpose |
|---|---|
| `tuning.json` | Used while choosing the saturation constant, half-life and threshold. |
| `heldout.json` | Written after tuning was frozen; never used to change parameters. |
| `heldout-hard.json` | Deliberately adversarial: decoys with the same brand or colour, vague descriptions, typos, distant times. |

The latest results are in [`results/matching-evaluation.md`](results/matching-evaluation.md). Highlights from the
held-out sets:

| Data set | R@1 | R@3 | MRR | True match suggested at 0.55 | Suggestion precision |
|---|---|---|---|---|---|
| held-out | 1.000 | 1.000 | 1.000 | 1.000 | 0.645 |
| held-out-hard | 0.583 | 1.000 | 0.792 | 0.917 | 0.524 |

How to read these honestly:

- The data sets are small (25 and 15 queries) and synthetic, written by the same author as the algorithm. They
  measure whether the rules behave as intended on plausible descriptions. **They are not evidence of real-world
  accuracy.**
- Each query has at most one true match, so P@3 is capped at 0.333. R@K and MRR are the informative ranking
  measures.
- On the hard set the true match is always in the top 3, but only first in 58% of cases. That is why the UI
  shows several ranked suggestions with reasons, rather than a single "this is it".
- At the 0.55 threshold roughly one in two suggestions is a wrong item. This is deliberate: a missed match is
  costlier than an extra card, and a claim still needs the finder to approve a private verification answer. The
  threshold sweep in the results file shows the trade-off (0.70 raises precision to 0.84 but loses ~7% of true
  matches).

## Complexity

For a report with *n* candidates after the SQL filter, scoring is O(n·t²) in the worst case, where t is the
number of tokens per description (fuzzy pairing compares token pairs with a length-bounded Levenshtein that exits
early). With descriptions capped at 2000 characters and candidates limited by category and time window, a request
scores tens to a few hundred candidates. Measured timings are in [BENCHMARKS.md](BENCHMARKS.md).

## Known limitations

- English-only text analysis; transliterated Malayalam or Hindi words only match exactly.
- Photos are not compared (no image similarity).
- Location distance is straight-line between fixed campus points, not walking distance.
- The weights were set by reasoning and checked on the tuning set, not learned. With real, labelled outcomes,
  the next step would be fitting them (for example logistic regression on the component scores), still
  without an LLM.
