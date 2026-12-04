package com.findback.report;

import java.util.EnumSet;
import java.util.Set;

public enum ReportStatus {
    /** Open and discoverable; can be matched and (for FOUND reports) claimed. */
    ACTIVE,
    /** A claim was approved; waiting for both parties to confirm the handover. */
    HANDOVER_PENDING,
    /** Item reunited with its owner after both parties confirmed the handover. */
    RETURNED,
    /** Closed by its owner (e.g. found it elsewhere). Can be reopened. */
    CLOSED,
    /** Hidden from the owner's active lists; kept for history. */
    ARCHIVED,
    /** Taken down by a moderator. Visible only to the owner and administrators. */
    REMOVED;

    /** Statuses shown in public browse results. */
    public static final Set<ReportStatus> PUBLICLY_LISTED = EnumSet.of(ACTIVE, HANDOVER_PENDING);

    /** Statuses whose detail page anyone may open. */
    public static final Set<ReportStatus> PUBLICLY_VISIBLE = EnumSet.of(ACTIVE, HANDOVER_PENDING, RETURNED, CLOSED);
}
