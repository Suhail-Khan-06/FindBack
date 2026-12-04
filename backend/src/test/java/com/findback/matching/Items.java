package com.findback.matching;

import com.findback.location.CampusLocation;
import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.report.ReportType;
import java.time.Instant;
import java.util.Map;

/** Test builders for {@link MatchableItem} with a small fixed campus. */
final class Items {

    static final Instant T0 = Instant.parse("2026-11-20T09:00:00Z");

    static final Map<String, CampusLocation> PLACES = Map.of(
            "LIBRARY", new CampusLocation("LIBRARY", "Central Library", "Academic", 320, 220),
            "CAFE", new CampusLocation("CAFE", "Coffee Kiosk", "Commons", 250, 300),
            "CANTEEN", new CampusLocation("CANTEEN", "Central Canteen", "Commons", 380, 450),
            "HOSTEL_1", new CampusLocation("HOSTEL_1", "Hostel Block 1", "Residential", 820, 650),
            "OTHER", new CampusLocation("OTHER", "Other / not sure", "Other", null, null));

    private Items() {}

    static Builder lost(long id) {
        return new Builder(id, ReportType.LOST);
    }

    static Builder found(long id) {
        return new Builder(id, ReportType.FOUND);
    }

    static final class Builder {
        private final long id;
        private final ReportType type;
        private Category category = Category.WALLETS;
        private String title = "Black leather wallet";
        private String description = "Bi-fold leather wallet with a library card";
        private String brand;
        private ItemColor color;
        private String place = "LIBRARY";
        private Instant at = T0;
        private boolean timeKnown = true;

        Builder(long id, ReportType type) {
            this.id = id;
            this.type = type;
        }

        Builder category(Category value) { category = value; return this; }
        Builder title(String value) { title = value; return this; }
        Builder description(String value) { description = value; return this; }
        Builder brand(String value) { brand = value; return this; }
        Builder color(ItemColor value) { color = value; return this; }
        Builder place(String value) { place = value; return this; }
        Builder hoursAfterT0(double hours) { at = T0.plusSeconds((long) (hours * 3600)); return this; }
        Builder timeUnknown() { timeKnown = false; return this; }

        MatchableItem build() {
            return new MatchableItem(id, type, category, title, description, brand, color, PLACES.get(place), at,
                    timeKnown);
        }
    }
}
