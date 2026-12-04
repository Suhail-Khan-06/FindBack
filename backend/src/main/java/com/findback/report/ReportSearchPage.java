package com.findback.report;

import com.findback.report.ReportDtos.ReportSummary;
import java.util.List;

/**
 * One page of search results. Counting every match of a broad (keyword-free) query costs a scan of all public
 * rows, so that count stops at {@link ReportSearchRepository#COUNT_CAP}; {@code totalIsLowerBound} then says
 * "at least". Keyword searches are always counted exactly.
 */
public record ReportSearchPage(List<ReportSummary> content, int page, int size, long totalElements, int totalPages,
        boolean totalIsLowerBound) {

    static ReportSearchPage of(List<ReportSummary> content, int page, int size, long total, boolean lowerBound) {
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new ReportSearchPage(content, page, size, total, totalPages, lowerBound);
    }
}
