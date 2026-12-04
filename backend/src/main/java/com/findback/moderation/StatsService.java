package com.findback.moderation;

import com.findback.moderation.ModerationDtos.AdminStats;
import com.findback.moderation.ModerationDtos.CategoryCount;
import com.findback.moderation.ModerationDtos.PublicStats;
import com.findback.moderation.ModerationDtos.WeeklyPoint;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aggregate statistics computed with SQL over persisted records (never cached or estimated). */
@Service
public class StatsService {

    private final JdbcTemplate jdbc;

    public StatsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public AdminStats adminStats() {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM users)                                                AS users,
                  (SELECT count(*) FROM users WHERE status = 'SUSPENDED')                     AS suspended,
                  (SELECT count(*) FROM reports WHERE type = 'LOST')                          AS lost,
                  (SELECT count(*) FROM reports WHERE type = 'FOUND')                         AS found,
                  (SELECT count(*) FROM reports WHERE type = 'LOST'
                      AND status IN ('ACTIVE', 'HANDOVER_PENDING'))                           AS active_lost,
                  (SELECT count(*) FROM reports WHERE type = 'FOUND'
                      AND status IN ('ACTIVE', 'HANDOVER_PENDING'))                           AS active_found,
                  (SELECT count(*) FROM claims WHERE completed_at IS NOT NULL)                AS recoveries,
                  (SELECT count(*) FROM claims WHERE status = 'PENDING')                      AS pending_claims,
                  (SELECT count(*) FROM claims WHERE status = 'APPROVED'
                      AND completed_at IS NULL)                                               AS pending_handovers,
                  (SELECT count(*) FROM claims WHERE status = 'REJECTED')                     AS rejected_claims,
                  (SELECT count(*) FROM report_flags WHERE status = 'OPEN')                   AS open_flags,
                  (SELECT count(*) FROM reports WHERE status = 'REMOVED')                     AS removed,
                  (SELECT avg(extract(epoch FROM (c.completed_at - r.created_at)) / 3600.0)
                     FROM claims c JOIN reports r ON r.id = c.report_id
                    WHERE c.completed_at IS NOT NULL)                                         AS avg_hours
                """);
        List<WeeklyPoint> weekly = jdbc.query("""
                SELECT to_char(w.week, 'YYYY-MM-DD') AS week,
                       (SELECT count(*) FROM reports r WHERE date_trunc('week', r.created_at) = w.week) AS reports,
                       (SELECT count(*) FROM claims c WHERE c.completed_at IS NOT NULL
                           AND date_trunc('week', c.completed_at) = w.week) AS recoveries
                  FROM generate_series(date_trunc('week', now()) - interval '7 weeks',
                                       date_trunc('week', now()), interval '1 week') AS w(week)
                 ORDER BY w.week
                """, (rs, i) -> new WeeklyPoint(rs.getString("week"), rs.getLong("reports"), rs.getLong("recoveries")));
        List<CategoryCount> categories = jdbc.query("""
                SELECT category,
                       count(*) FILTER (WHERE type = 'LOST')  AS lost,
                       count(*) FILTER (WHERE type = 'FOUND') AS found
                  FROM reports GROUP BY category ORDER BY count(*) DESC, category
                """, (rs, i) -> new CategoryCount(rs.getString("category"), rs.getLong("lost"), rs.getLong("found")));
        Number avg = (Number) row.get("avg_hours");
        return new AdminStats(l(row, "users"), l(row, "suspended"), l(row, "lost"), l(row, "found"),
                l(row, "active_lost"), l(row, "active_found"), l(row, "recoveries"), l(row, "pending_claims"),
                l(row, "pending_handovers"), l(row, "rejected_claims"), l(row, "open_flags"), l(row, "removed"),
                avg == null ? null : Math.round(avg.doubleValue() * 10) / 10.0, weekly, categories);
    }

    @Transactional(readOnly = true)
    public PublicStats publicStats() {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM reports WHERE type = 'LOST' AND status IN ('ACTIVE', 'HANDOVER_PENDING'))  AS active_lost,
                  (SELECT count(*) FROM reports WHERE type = 'FOUND' AND status IN ('ACTIVE', 'HANDOVER_PENDING')) AS active_found,
                  (SELECT count(*) FROM claims WHERE completed_at IS NOT NULL)                                    AS recoveries
                """);
        return new PublicStats(l(row, "active_lost"), l(row, "active_found"), l(row, "recoveries"));
    }

    private static long l(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }
}
