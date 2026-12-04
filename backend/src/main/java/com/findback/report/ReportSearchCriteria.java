package com.findback.report;

import java.time.LocalDate;
import java.util.Set;

public record ReportSearchCriteria(ReportType type, String query, Set<Category> categories, String locationCode,
        LocalDate from, LocalDate to, Sort sort, int page, int size) {

    public enum Sort {
        NEWEST,
        OLDEST,
        RECENTLY_OCCURRED,
        RELEVANCE
    }
}
