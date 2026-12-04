package com.findback.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Create/update payload. The date and optional time are local to the campus; an unknown time is
 * stored as midday with {@code timeKnown=false}, which widens the matching engine's time tolerance.
 */
public record ReportForm(
        @NotBlank(message = "Give the item a short title") @Size(min = 3, max = 100, message = "Title must be 3–100 characters")
        String title,
        @NotNull(message = "Choose a category") Category category,
        @Size(max = 60, message = "Brand must be at most 60 characters") String brand,
        ItemColor color,
        @NotBlank(message = "Describe the item") @Size(min = 10, max = 2000, message = "Description must be 10–2000 characters")
        String description,
        @NotBlank(message = "Choose a location") @Size(max = 40) String locationCode,
        @Size(max = 120, message = "Location detail must be at most 120 characters") String locationDetail,
        @NotNull(message = "Choose a date") @PastOrPresent(message = "The date cannot be in the future")
        LocalDate occurredDate,
        LocalTime occurredTime,
        @Size(max = 200, message = "Question must be at most 200 characters") String verificationQuestion,
        @Size(max = 1000, message = "Private notes must be at most 1000 characters") String privateNotes) {}
