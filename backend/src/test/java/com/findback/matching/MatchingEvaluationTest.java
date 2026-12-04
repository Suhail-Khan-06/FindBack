package com.findback.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.findback.location.CampusLocation;
import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.report.ReportType;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Offline ranking evaluation of the matching engine on hand-written SYNTHETIC datasets.
 *
 * <p>Each lost-item query is ranked against the whole found-item pool of its dataset. The tuning set
 * was used to choose the suggestion threshold; the held-out set was written separately and is only
 * evaluated. Results are written to {@code target/evaluation/matching-evaluation.md}.
 *
 * <p>The assertions are regression guards (set just below the first observed results), not targets.
 */
class MatchingEvaluationTest {

    private static final Instant ANCHOR = Instant.parse("2026-10-01T03:30:00Z");
    private static final double[] SWEEP = {0.30, 0.35, 0.40, 0.45, 0.50, 0.55, 0.60, 0.65, 0.70};
    private static Map<String, CampusLocation> places;

    record Dataset(String name, String note, Map<String, MatchableItem> found, List<Query> queries) {}

    record Query(String id, MatchableItem item, Set<String> relevant) {}

    record Metrics(int queries, int positives, double p1, double p3, double r1, double r3, double r5, double mrr,
            double suggestionRecall, double suggestionPrecision, double negativesWithNoSuggestion,
            double meanFalseSuggestions) {}

    @BeforeAll
    static void loadCampus() throws IOException {
        places = loadPlacesFromMigration();
    }

    @Test
    void evaluateTuningAndHeldOutSets() throws IOException {
        MatchingEngine engine = new MatchingEngine(MatchingSettings.defaults());
        double threshold = MatchingSettings.defaults().minSuggestionScore();
        Dataset tuning = load("tuning");
        Map<Double, Metrics> sweep = new LinkedHashMap<>();
        for (double candidate : SWEEP) {
            sweep.put(candidate, evaluate(engine, tuning, candidate));
        }
        // Threshold selection mode: look at the tuning set only, never at held-out data.
        if (Boolean.getBoolean("findback.eval.tuningOnly")) {
            System.out.println(report(List.of(tuning), List.of(evaluate(engine, tuning, threshold)), sweep, engine));
            return;
        }
        Dataset heldOut = load("heldout");
        Dataset hard = load("heldout-hard");
        List<Dataset> datasets = List.of(tuning, heldOut, hard);
        List<Metrics> metrics = datasets.stream().map(d -> evaluate(engine, d, threshold)).toList();
        Metrics heldOutMetrics = metrics.get(1);

        String report = report(datasets, metrics, sweep, engine);
        Path out = Path.of("target", "evaluation", "matching-evaluation.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println(report);

        // Determinism: a second run must give identical metrics.
        assertThat(evaluate(engine, heldOut, MatchingSettings.defaults().minSuggestionScore())).isEqualTo(heldOutMetrics);
        // Regression guards.
        assertThat(metrics.get(0).r5()).isGreaterThanOrEqualTo(0.9);
        assertThat(metrics.get(1).r5()).isGreaterThanOrEqualTo(0.85);
    }

    // --- Metrics ------------------------------------------------------------------------------------

    static Metrics evaluate(MatchingEngine engine, Dataset data, double threshold) {
        int positives = 0;
        double p1 = 0, p3 = 0, r1 = 0, r3 = 0, r5 = 0, mrr = 0;
        int suggestedTrue = 0, suggestedTotal = 0, negatives = 0, negativesEmpty = 0, falseSuggestions = 0;
        for (Query query : data.queries()) {
            List<String> ranked = engine.rankAll(query.item(), data.found().values()).stream()
                    .map(m -> idOf(data, m.candidate())).toList();
            List<String> suggested = engine.rankAll(query.item(), data.found().values()).stream()
                    .filter(m -> m.result().score() >= threshold)
                    .limit(engine.settings().maxSuggestions())
                    .map(m -> idOf(data, m.candidate())).toList();
            long trueSuggested = suggested.stream().filter(query.relevant()::contains).count();
            suggestedTotal += suggested.size();
            suggestedTrue += (int) trueSuggested;
            falseSuggestions += suggested.size() - (int) trueSuggested;
            if (query.relevant().isEmpty()) {
                negatives++;
                if (suggested.isEmpty()) {
                    negativesEmpty++;
                }
                continue;
            }
            positives++;
            int relevant = query.relevant().size();
            p1 += hits(ranked, query.relevant(), 1) / 1.0;
            p3 += hits(ranked, query.relevant(), 3) / 3.0;
            r1 += hits(ranked, query.relevant(), 1) / (double) relevant;
            r3 += hits(ranked, query.relevant(), 3) / (double) relevant;
            r5 += hits(ranked, query.relevant(), 5) / (double) relevant;
            for (int i = 0; i < ranked.size(); i++) {
                if (query.relevant().contains(ranked.get(i))) {
                    mrr += 1.0 / (i + 1);
                    break;
                }
            }
        }
        int n = data.queries().size();
        return new Metrics(n, positives, round(p1 / positives), round(p3 / positives), round(r1 / positives),
                round(r3 / positives), round(r5 / positives), round(mrr / positives),
                round((double) suggestedTrue / positives),
                suggestedTotal == 0 ? 0 : round((double) suggestedTrue / suggestedTotal),
                negatives == 0 ? 0 : round((double) negativesEmpty / negatives),
                round((double) falseSuggestions / n));
    }

    private static int hits(List<String> ranked, Set<String> relevant, int k) {
        return (int) ranked.stream().limit(k).filter(relevant::contains).count();
    }

    private static String idOf(Dataset data, MatchableItem item) {
        return data.found().entrySet().stream().filter(e -> e.getValue() == item).findFirst().orElseThrow().getKey();
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    // --- Report -------------------------------------------------------------------------------------

    private static String report(List<Dataset> datasets, List<Metrics> metrics, Map<Double, Metrics> sweep,
            MatchingEngine engine) {
        String nl = "\n";
        StringBuilder sb = new StringBuilder();
        sb.append("# Matching evaluation (synthetic data)").append(nl).append(nl);
        sb.append("Generated by `MatchingEvaluationTest`. Datasets are hand-written and synthetic; they are not real ")
                .append("reports and the results say nothing about real-world accuracy.").append(nl).append(nl);
        sb.append("| Dataset | Queries | With a true match | Found pool |").append(nl).append("|---|---|---|---|").append(nl);
        for (int i = 0; i < datasets.size(); i++) {
            sb.append(row(datasets.get(i).name(), metrics.get(i).queries(), metrics.get(i).positives(),
                    datasets.get(i).found().size()));
        }
        sb.append(nl).append("## Ranking quality (no threshold; queries with a true match)").append(nl).append(nl);
        sb.append("| Dataset | P@1 | P@3 | R@1 | R@3 | R@5 | MRR |").append(nl).append("|---|---|---|---|---|---|---|").append(nl);
        for (int i = 0; i < datasets.size(); i++) {
            Metrics m = metrics.get(i);
            sb.append(String.format(Locale.ROOT, "| %s | %.3f | %.3f | %.3f | %.3f | %.3f | %.3f |%n",
                    datasets.get(i).name(), m.p1(), m.p3(), m.r1(), m.r3(), m.r5(), m.mrr()));
        }
        sb.append(nl).append("Each positive query has exactly one true match, so P@3 cannot exceed 0.333.").append(nl);
        sb.append(String.format(Locale.ROOT, "%n## Suggestions at the configured threshold (score >= %.2f)%n%n",
                engine.settings().minSuggestionScore()));
        sb.append("| Dataset | True match suggested | Suggestion precision | No-match queries with zero suggestions | False suggestions / query |")
                .append(nl).append("|---|---|---|---|---|").append(nl);
        for (int i = 0; i < datasets.size(); i++) {
            sb.append(suggestionRow(datasets.get(i).name(), metrics.get(i)));
        }
        sb.append(nl).append("## Threshold sweep (tuning set only)").append(nl).append(nl);
        sb.append("| Threshold | True match suggested | Suggestion precision | No-match queries empty | False / query |")
                .append(nl).append("|---|---|---|---|---|").append(nl);
        sweep.forEach((threshold, m) -> sb.append(String.format(Locale.ROOT, "| %.2f | %.3f | %.3f | %.3f | %.3f |%n",
                threshold, m.suggestionRecall(), m.suggestionPrecision(), m.negativesWithNoSuggestion(),
                m.meanFalseSuggestions())));
        return sb.toString();
    }

    private static String row(String name, int queries, int positives, int pool) {
        return "| " + name + " | " + queries + " | " + positives + " | " + pool + " |\n";
    }

    private static String suggestionRow(String name, Metrics m) {
        return String.format(Locale.ROOT, "| %s | %.3f | %.3f | %.3f | %.3f |%n", name, m.suggestionRecall(),
                m.suggestionPrecision(), m.negativesWithNoSuggestion(), m.meanFalseSuggestions());
    }

    // --- Loading ------------------------------------------------------------------------------------

    static Dataset load(String file) throws IOException {
        try (InputStream in = MatchingEvaluationTest.class.getResourceAsStream("/evaluation/" + file + ".json")) {
            JsonNode root = JsonMapper.builder().build().readTree(in);
            Map<String, MatchableItem> found = new LinkedHashMap<>();
            long nextId = 1;
            for (JsonNode node : root.get("found")) {
                found.put(node.get("id").asString(), item(nextId++, ReportType.FOUND, node));
            }
            List<Query> queries = new ArrayList<>();
            for (JsonNode node : root.get("queries")) {
                Set<String> relevant = new java.util.HashSet<>();
                node.get("relevant").forEach(r -> relevant.add(r.asString()));
                assertThat(found.keySet()).containsAll(relevant);
                queries.add(new Query(node.get("id").asString(), item(nextId++, ReportType.LOST, node), relevant));
            }
            return new Dataset(root.get("name").asString(), root.get("note").asString(), found, queries);
        }
    }

    private static MatchableItem item(long id, ReportType type, JsonNode node) {
        CampusLocation location = places.get(node.get("loc").asString());
        assertThat(location).as("location %s", node.get("loc")).isNotNull();
        return new MatchableItem(id, type, Category.valueOf(node.get("cat").asString()), node.get("title").asString(),
                node.get("desc").asString(), text(node, "brand"),
                node.has("color") ? ItemColor.valueOf(node.get("color").asString()) : null, location,
                ANCHOR.plusSeconds(Math.round(node.get("h").asDouble() * 3600)),
                !node.has("timeKnown") || node.get("timeKnown").asBoolean());
    }

    private static String text(JsonNode node, String field) {
        return node.has(field) ? node.get(field).asString() : null;
    }

    /** Reuses the production campus definition so evaluation and runtime distances agree. */
    static Map<String, CampusLocation> loadPlacesFromMigration() throws IOException {
        String sql;
        try (InputStream in = MatchingEvaluationTest.class
                .getResourceAsStream("/db/migration/V2__locations_and_reports.sql")) {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Pattern row = Pattern.compile("\\('([A-Z_0-9]+)',\\s*'([^']+)',\\s*'([^']+)',\\s*(NULL|-?\\d+),\\s*(NULL|-?\\d+)");
        Matcher m = row.matcher(sql);
        Map<String, CampusLocation> result = new HashMap<>();
        while (m.find()) {
            Integer x = "NULL".equals(m.group(4)) ? null : Integer.valueOf(m.group(4));
            Integer y = "NULL".equals(m.group(5)) ? null : Integer.valueOf(m.group(5));
            result.put(m.group(1), new CampusLocation(m.group(1), m.group(2), m.group(3), x, y));
        }
        assertThat(result).hasSizeGreaterThan(10);
        return result;
    }
}
