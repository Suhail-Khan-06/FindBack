package com.findback.matching;

import com.findback.location.CampusLocation;
import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.report.Report;
import com.findback.report.ReportType;
import java.time.Instant;

/**
 * The attributes the matching engine reads, decoupled from JPA so the engine can be unit tested and
 * evaluated offline on a labelled dataset.
 */
public record MatchableItem(Long id, ReportType type, Category category, String title, String description,
        String brand, ItemColor color, CampusLocation location, Instant occurredAt, boolean timeKnown) {

    public static MatchableItem from(Report report) {
        return new MatchableItem(report.getId(), report.getType(), report.getCategory(), report.getTitle(),
                report.getDescription(), report.getBrand(), report.getColor(), report.getLocation(),
                report.getOccurredAt(), report.isTimeKnown());
    }
}
