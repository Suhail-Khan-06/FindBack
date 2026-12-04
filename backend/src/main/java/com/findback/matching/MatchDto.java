package com.findback.matching;

import com.findback.report.ReportDtos.ReportSummary;
import java.util.List;

/** A ranked candidate with its explanation, as shown on the "Suggested matches" page. */
public record MatchDto(ReportSummary report, double score, MatchResult.Tier tier, String tierLabel,
        MatchResult.Components components, List<String> matching, List<String> conflicting, List<String> unknown,
        String summary) {

    static MatchDto of(ReportSummary report, MatchResult result) {
        return new MatchDto(report, result.score(), result.tier(), result.tier().label(), result.components(),
                result.matching(), result.conflicting(), result.unknown(), result.summary());
    }
}
