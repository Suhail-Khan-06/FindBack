package com.findback.report;

/** Published after a report is created or its matchable details change (consumed by the matching module). */
public record ReportSavedEvent(Long reportId) {}
