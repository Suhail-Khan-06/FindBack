package com.findback.report;

public enum ReportType {
    LOST,
    FOUND;

    public ReportType opposite() {
        return this == LOST ? FOUND : LOST;
    }
}
