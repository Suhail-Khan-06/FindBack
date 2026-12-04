package com.findback.benchmark;

import static com.findback.support.Fixtures.principal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.claim.ClaimService;
import com.findback.config.FindBackProperties;
import com.findback.matching.MatchingService;
import com.findback.report.Category;
import com.findback.report.ReportSearchCriteria;
import com.findback.report.ReportSearchRepository;
import com.findback.report.ReportType;
import com.findback.support.Fixtures;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Performance benchmarks on a real PostgreSQL with a deterministic synthetic data set.
 *
 * <p>Excluded from the normal build (tag "benchmark"); run with
 * {@code ./mvnw test -Dtest=PerformanceBenchmarkTest -DexcludedTestGroups=none}. Results are written to
 * {@code target/benchmarks/benchmark-results.md} together with the environment they were measured on.
 * Numbers are machine-specific: they show orders of magnitude and regressions, not production capacity.
 */
@Tag("benchmark")
class PerformanceBenchmarkTest extends IntegrationTest {

    private static final int REPORTS = 10_000;
    private static final int SCALED_REPORTS = 100_000;
    private static final int OWNERS = 40;
    private static final int WARMUP = 30;
    private static final int SAMPLES = 300;

    @Autowired
    private ReportSearchRepository search;
    @Autowired
    private MatchingService matching;
    @Autowired
    private ClaimService claims;
    @Autowired
    private FindBackProperties properties;

    private final StringBuilder out = new StringBuilder();

    @Test
    void benchmark() throws Exception {
        long seedStart = System.nanoTime();
        List<User> owners = new ArrayList<>();
        for (int i = 0; i < OWNERS; i++) {
            owners.add(fixtures.user("Bench Owner " + (char) ('A' + i % 26) + (char) ('a' + i / 26)));
        }
        seedReports(owners, REPORTS, 20261204L);
        jdbc.execute("ANALYZE");
        double seedSeconds = (System.nanoTime() - seedStart) / 1e9;

        header(seedSeconds);
        out.append("# Phase 1: ").append(String.format(Locale.ROOT, "%,d", REPORTS)).append(" reports\n\n");
        searchBenchmarks();
        httpSearchBenchmark();
        matchingBenchmark(owners);
        queryPlans();

        long scaleStart = System.nanoTime();
        seedReports(owners, SCALED_REPORTS - REPORTS, 20261205L);
        jdbc.execute("ANALYZE");
        out.append("# Phase 2: scaled to ").append(String.format(Locale.ROOT, "%,d", SCALED_REPORTS))
                .append(" reports\n\nSame generator, different seed; loading the extra rows took ")
                .append(String.format(Locale.ROOT, "%.1f", (System.nanoTime() - scaleStart) / 1e9)).append(" s.\n\n");
        searchBenchmarks();
        matchingBenchmark(owners);
        queryPlans();

        out.append("# Concurrency\n\n");
        concurrencyBenchmark();

        Path file = Path.of("target", "benchmarks", "benchmark-results.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, out.toString());
        System.out.println(out);
    }

    // --- data ---------------------------------------------------------------------------------------

    private static final Map<Category, String[]> NOUNS = Map.of(
            Category.WALLETS, new String[] {"wallet", "purse", "card holder"},
            Category.ID_CARDS, new String[] {"ID card", "library card", "student card"},
            Category.KEYS, new String[] {"keys", "key ring", "bike key"},
            Category.ELECTRONICS, new String[] {"earbuds", "charger", "phone", "calculator", "power bank"},
            Category.BAGS, new String[] {"backpack", "tote bag", "laptop bag", "sling bag"},
            Category.CLOTHING, new String[] {"hoodie", "jacket", "cap", "scarf"},
            Category.BOOKS, new String[] {"textbook", "notebook", "lab record"},
            Category.ACCESSORIES, new String[] {"watch", "spectacles", "bracelet", "umbrella"},
            Category.OTHER, new String[] {"water bottle", "lunch box", "pencil case"});
    private static final String[] COLORS = {"BLACK", "WHITE", "GREY", "SILVER", "BLUE", "RED", "GREEN", "BROWN"};
    private static final String[] BRANDS = {null, null, "Wildcraft", "Apple", "Samsung", "Casio", "Milton", "Boat",
            "Skybags", "Titan", "Dell", "Puma"};
    private static final String[] DETAILS = {"with a sticker on the back", "slightly scratched", "with a red keychain",
            "with initials written inside", "in a zip pouch", "with a torn strap", "with a name tag",
            "left near the window", "covered in doodles", "with a broken zip"};

    private void seedReports(List<User> owners, int count, long seed) {
        Random random = new Random(seed);
        List<String> locations = jdbc.queryForList(
                "SELECT code FROM campus_locations WHERE x_meters IS NOT NULL ORDER BY code", String.class);
        Category[] categories = Category.values();
        Instant now = Instant.now();
        List<Object[]> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Category category = categories[random.nextInt(categories.length)];
            String[] nouns = NOUNS.get(category);
            String noun = nouns[random.nextInt(nouns.length)];
            String color = COLORS[random.nextInt(COLORS.length)];
            String brand = BRANDS[random.nextInt(BRANDS.length)];
            String type = random.nextBoolean() ? "LOST" : "FOUND";
            String status = random.nextInt(100) < 85 ? "ACTIVE" : (random.nextBoolean() ? "RETURNED" : "CLOSED");
            Instant occurred = now.minus(random.nextInt(120 * 24 * 60), ChronoUnit.MINUTES);
            Instant created = occurred.plus(random.nextInt(48 * 60), ChronoUnit.MINUTES);
            if (created.isAfter(now)) {
                created = now;
            }
            String title = cap(color.toLowerCase(Locale.ROOT)) + " " + (brand == null ? "" : brand + " ") + noun;
            String description = cap(noun) + " " + DETAILS[random.nextInt(DETAILS.length)] + ", "
                    + DETAILS[random.nextInt(DETAILS.length)] + ".";
            rows.add(new Object[] {owners.get(random.nextInt(owners.size())).getId(), type, status, title,
                    category.name(), brand, color, description, locations.get(random.nextInt(locations.size())),
                    Timestamp.from(occurred), random.nextInt(4) > 0, "FOUND".equals(type) ? "What is inside?" : null,
                    Timestamp.from(created)});
        }
        jdbc.batchUpdate("""
                INSERT INTO reports (owner_id, type, status, title, category, brand, color, description, location_code,
                                     occurred_at, time_known, verification_question, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())""", rows);
    }

    private static String cap(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // --- benchmarks ---------------------------------------------------------------------------------

    private void searchBenchmarks() {
        LocalDate today = LocalDate.now(properties.zoneId());
        Map<String, ReportSearchCriteria> cases = new LinkedHashMap<>();
        cases.put("Browse newest (all types, page 1)", criteria(null, null, null, null, null, ReportSearchCriteria.Sort.NEWEST, 0));
        cases.put("Browse found, deep page (page 20)", criteria(ReportType.FOUND, null, null, null, null, ReportSearchCriteria.Sort.NEWEST, 20));
        cases.put("Keyword \"blue backpack\" (relevance)", criteria(null, "blue backpack", null, null, null, ReportSearchCriteria.Sort.RELEVANCE, 0));
        cases.put("Keyword prefix \"earb\"", criteria(ReportType.FOUND, "earb", null, null, null, ReportSearchCriteria.Sort.NEWEST, 0));
        cases.put("Category Electronics + Accessories", criteria(ReportType.LOST, null, EnumSet.of(Category.ELECTRONICS, Category.ACCESSORIES), null, null, ReportSearchCriteria.Sort.NEWEST, 0));
        cases.put("Location + last 14 days", criteria(null, null, null, "LIBRARY", today.minusDays(14), ReportSearchCriteria.Sort.RECENTLY_OCCURRED, 0));
        cases.put("All filters combined", criteria(ReportType.FOUND, "wallet", EnumSet.of(Category.WALLETS), "LIBRARY", today.minusDays(60), ReportSearchCriteria.Sort.RELEVANCE, 0));

        section("Search latency (repository: capped count + page query, 12 results per page)");
        table("Query", "Matches", "p50 ms", "p95 ms", "p99 ms", "max ms");
        for (var entry : cases.entrySet()) {
            ReportSearchCriteria c = entry.getValue();
            long total = search.search(c, properties.zoneId()).total();
            Stats s = measure(() -> search.search(c, properties.zoneId()));
            row(entry.getKey(), Long.toString(total), s.p50(), s.p95(), s.p99(), s.max());
        }
    }

    private static ReportSearchCriteria criteria(ReportType type, String q, Set<Category> categories, String location,
            LocalDate from, ReportSearchCriteria.Sort sort, int page) {
        return new ReportSearchCriteria(type, q, categories, location, from, null, sort, page, 12);
    }

    private void httpSearchBenchmark() {
        section("Search latency through the full HTTP stack (MockMvc: security filters, validation, JSON)");
        table("Request", "p50 ms", "p95 ms", "p99 ms", "max ms");
        for (String url : List.of("/api/reports?size=12", "/api/reports?q=black+wallet&sort=RELEVANCE",
                "/api/reports?type=LOST&category=ELECTRONICS&category=BAGS")) {
            Stats s = measure(() -> {
                try {
                    mvc.perform(get(url)).andExpect(status().isOk());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                return null;
            });
            row("GET " + url, s.p50(), s.p95(), s.p99(), s.max());
        }
    }

    private void matchingBenchmark(List<User> owners) {
        List<Long[]> lost = jdbc.query("""
                SELECT id, owner_id FROM reports WHERE type = 'LOST' AND status = 'ACTIVE' ORDER BY id LIMIT 100""",
                (rs, i) -> new Long[] {rs.getLong(1), rs.getLong(2)});
        Map<Long, UserPrincipal> principals = new LinkedHashMap<>();
        owners.forEach(u -> principals.put(u.getId(), principal(u)));
        List<Integer> candidateCounts = new ArrayList<>();
        for (Long[] l : lost) {
            candidateCounts.add(jdbc.queryForObject("""
                    SELECT count(*) FROM reports f, reports l
                     WHERE l.id = ? AND f.type = 'FOUND' AND f.status = 'ACTIVE' AND f.owner_id <> l.owner_id
                       AND f.occurred_at BETWEEN l.occurred_at - interval '1 day' AND l.occurred_at + interval '30 days'
                    """, Integer.class, l[0]));
        }
        AtomicInteger cursor = new AtomicInteger();
        AtomicInteger suggestions = new AtomicInteger();
        Stats s = measure(() -> {
            Long[] l = lost.get(cursor.getAndIncrement() % lost.size());
            suggestions.addAndGet(matching.matchesFor(l[0], principals.get(l[1])).size());
            return null;
        });
        double avgCandidates = candidateCounts.stream().mapToInt(Integer::intValue).average().orElse(0);
        section("Matching (live suggestions for one lost report: candidate query + scoring + ranking)");
        out.append("Each sample ranks one of ").append(lost.size()).append(" active lost reports against the active found ")
                .append("reports in its time window (about ").append(Math.round(avgCandidates))
                .append(" before the category filter).\n\n");
        table("Operation", "p50 ms", "p95 ms", "p99 ms", "max ms");
        row("matchesFor(lostReport)", s.p50(), s.p95(), s.p99(), s.max());
    }

    private void queryPlans() {
        section("Query plans (EXPLAIN ANALYZE, warm cache)");
        out.append("PostgreSQL picks the access path from table statistics; the plans below are what it chose, "
                + "not forced.\n\n");
        plan("Keyword search page", """
                SELECT r.id FROM reports r
                 WHERE r.status IN ('ACTIVE', 'HANDOVER_PENDING') AND r.search_vector @@ to_tsquery('english', 'blue:* & backpack:*')
                 ORDER BY ts_rank(r.search_vector, to_tsquery('english', 'blue:* & backpack:*')) DESC, r.created_at DESC, r.id DESC
                 LIMIT 12""", "ix_reports_search");
        plan("Browse found items, newest first", """
                SELECT r.id FROM reports r
                 WHERE r.status IN ('ACTIVE', 'HANDOVER_PENDING') AND r.type = 'FOUND'
                 ORDER BY r.created_at DESC, r.id DESC LIMIT 12""", "ix_reports_public_type_created");
        plan("Browse all types, newest first", """
                SELECT r.id FROM reports r
                 WHERE r.status IN ('ACTIVE', 'HANDOVER_PENDING')
                 ORDER BY r.created_at DESC, r.id DESC LIMIT 12""", "ix_reports_public_created");
        plan("Capped count for a broad query (no keyword)", """
                SELECT count(*) FROM (SELECT 1 FROM reports r WHERE r.status IN ('ACTIVE', 'HANDOVER_PENDING')
                 AND r.type = 'FOUND' LIMIT 1001) capped""", "ix_reports_public_type_created");
        plan("Category filter with date range", """
                SELECT r.id FROM reports r
                 WHERE r.status IN ('ACTIVE', 'HANDOVER_PENDING') AND r.category = 'ELECTRONICS' AND r.type = 'LOST'
                   AND r.occurred_at >= now() - interval '14 days'
                 ORDER BY r.created_at DESC, r.id DESC LIMIT 12""", "ix_reports_category");
    }

    private void plan(String title, String sql, String designedFor) {
        List<String> lines = jdbc.queryForList("EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) " + sql, String.class);
        String text = String.join("\n", lines);
        String path = text.contains(designedFor) ? "uses `" + designedFor + "`"
                : text.contains("Seq Scan") ? "sequential scan (index `" + designedFor + "` not chosen)"
                : "other index path";
        out.append("**").append(title).append("**: ").append(path).append("\n\n```sql\n").append(sql.strip())
                .append("\n```\n\n```text\n").append(text).append("\n```\n\n");
    }

    private void concurrencyBenchmark() throws Exception {
        int rounds = 30;
        int threads = 8;
        User finder = fixtures.user("Bench Finder");
        int successes = 0;
        int conflicts = 0;
        int unexpected = 0;
        List<Double> roundMillis = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int round = 0; round < rounds; round++) {
                Long reportId = fixtures.found(finder, Fixtures.form("Contested item " + round)
                        .category(Category.OTHER)).id();
                List<Long> claimIds = new ArrayList<>();
                // Fresh claimants each round: the per-user daily claim limit is part of the product.
                for (int t = 0; t < threads; t++) {
                    User c = fixtures.user("Bench Claimant " + (char) ('A' + round % 26) + (char) ('a' + t));
                    claimIds.add(claims.submit(reportId, new SubmitClaim("my answer", null, null), principal(c)).id());
                }
                CyclicBarrier barrier = new CyclicBarrier(threads);
                List<Future<Boolean>> futures = new ArrayList<>();
                long start = System.nanoTime();
                for (Long claimId : claimIds) {
                    futures.add(pool.submit(() -> {
                        barrier.await();
                        try {
                            claims.approve(claimId, null, principal(finder));
                            return true;
                        } catch (RuntimeException e) {
                            return false;
                        }
                    }));
                }
                int approvedThisRound = 0;
                for (Future<Boolean> f : futures) {
                    if (f.get()) {
                        approvedThisRound++;
                    }
                }
                roundMillis.add((System.nanoTime() - start) / 1e6);
                Long approvedInDb = jdbc.queryForObject(
                        "SELECT count(*) FROM claims WHERE report_id = ? AND status = 'APPROVED'", Long.class, reportId);
                if (approvedThisRound == 1 && approvedInDb == 1) {
                    successes++;
                    conflicts += threads - 1;
                } else {
                    unexpected++;
                }
            }
        } finally {
            pool.shutdownNow();
        }
        Stats s = Stats.of(roundMillis);
        section("Concurrent approval (" + threads + " threads approve different claims on the same item at once)");
        table("Rounds", "Exactly one approval", "Rejected attempts", "Anomalies", "p50 round ms", "p95 round ms");
        row(Integer.toString(rounds), Integer.toString(successes), Integer.toString(conflicts),
                Integer.toString(unexpected), s.p50(), s.p95());
        assertThat(unexpected).isZero();
    }

    // --- measurement & output -----------------------------------------------------------------------

    private record Stats(String p50, String p95, String p99, String max) {
        static Stats of(List<Double> millis) {
            List<Double> sorted = millis.stream().sorted().toList();
            return new Stats(f(pct(sorted, 50)), f(pct(sorted, 95)), f(pct(sorted, 99)), f(sorted.getLast()));
        }

        private static double pct(List<Double> sorted, int p) {
            int index = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
            return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
        }

        private static String f(double v) {
            return String.format(Locale.ROOT, "%.2f", v);
        }
    }

    private static Stats measure(Supplier<?> action) {
        for (int i = 0; i < WARMUP; i++) {
            action.get();
        }
        List<Double> millis = new ArrayList<>(SAMPLES);
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            action.get();
            millis.add((System.nanoTime() - start) / 1e6);
        }
        return Stats.of(millis);
    }

    private void header(double seedSeconds) {
        var runtime = Runtime.getRuntime();
        String pg = jdbc.queryForObject("SHOW server_version", String.class);
        out.append("# FindBack benchmark results\n\n")
                .append("Generated by `PerformanceBenchmarkTest` on ").append(Instant.now().truncatedTo(ChronoUnit.SECONDS))
                .append(". Machine-specific; compare runs on the same machine only.\n\n")
                .append("| Environment | Value |\n|---|---|\n")
                .append("| OS | ").append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.version")).append(" |\n")
                .append("| CPU threads | ").append(runtime.availableProcessors()).append(" |\n")
                .append("| JVM | ").append(System.getProperty("java.vm.name")).append(' ').append(System.getProperty("java.version"))
                .append(", max heap ").append(runtime.maxMemory() / (1024 * 1024)).append(" MB |\n")
                .append("| PostgreSQL | ").append(pg).append(" (").append(System.getenv().getOrDefault("FINDBACK_TEST_DB", "auto"))
                .append(" test database, same machine) |\n")
                .append("| Data set | ").append(REPORTS).append(" synthetic reports (seed 20261204), then scaled to ").append(SCALED_REPORTS).append(", ").append(OWNERS)
                .append(" owners, 9 categories, ~85% active |\n")
                .append("| Method | ").append(WARMUP).append(" warm-up + ").append(SAMPLES)
                .append(" timed iterations per case, single thread, System.nanoTime |\n")
                .append("| Data load | ").append(String.format(Locale.ROOT, "%.1f", seedSeconds)).append(" s (batch insert + ANALYZE) |\n")
                .append("| JVM uptime at start | ").append(ManagementFactory.getRuntimeMXBean().getUptime() / 1000).append(" s |\n\n");
    }

    private void section(String title) {
        out.append("## ").append(title).append("\n\n");
    }

    private void table(String... headers) {
        out.append("| ").append(String.join(" | ", headers)).append(" |\n|");
        out.append("---|".repeat(headers.length)).append('\n');
    }

    private void row(String... cells) {
        out.append("| ").append(String.join(" | ", cells)).append(" |\n");
    }

}
