package com.findback.report;

import java.sql.Timestamp;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Public browse/search, executed entirely in PostgreSQL with explicit SQL so the access path is
 * easy to reason about (see docs/DATABASE_DESIGN.md for EXPLAIN output). Returns one page of ids
 * plus the total count; entities are then loaded by primary key.
 */
@Repository
public class ReportSearchRepository {

    public record IdPage(List<Long> ids, long total) {}

    private static final int MAX_TERMS = 8;

    private final NamedParameterJdbcTemplate jdbc;

    public ReportSearchRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public IdPage search(ReportSearchCriteria criteria, ZoneId zone) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> where = new ArrayList<>();
        where.add("r.status IN ('ACTIVE', 'HANDOVER_PENDING')");
        if (criteria.type() != null) {
            where.add("r.type = :type");
            params.addValue("type", criteria.type().name());
        }
        String tsQuery = toPrefixTsQuery(criteria.query());
        if (tsQuery != null) {
            where.add("r.search_vector @@ to_tsquery('english', :tsq)");
            params.addValue("tsq", tsQuery);
        }
        if (criteria.categories() != null && !criteria.categories().isEmpty()) {
            where.add("r.category IN (:categories)");
            params.addValue("categories", criteria.categories().stream().map(Enum::name).toList());
        }
        if (criteria.locationCode() != null && !criteria.locationCode().isBlank()) {
            where.add("r.location_code = :location");
            params.addValue("location", criteria.locationCode());
        }
        if (criteria.from() != null) {
            where.add("r.occurred_at >= :from");
            params.addValue("from", Timestamp.from(criteria.from().atStartOfDay(zone).toInstant()));
        }
        if (criteria.to() != null) {
            where.add("r.occurred_at < :toExclusive");
            params.addValue("toExclusive", Timestamp.from(criteria.to().plusDays(1).atStartOfDay(zone).toInstant()));
        }
        String whereSql = String.join(" AND ", where);

        Long total = jdbc.queryForObject("SELECT count(*) FROM reports r WHERE " + whereSql, params, Long.class);
        if (total == null || total == 0) {
            return new IdPage(List.of(), 0);
        }
        params.addValue("limit", criteria.size());
        params.addValue("offset", (long) criteria.page() * criteria.size());
        String sql = "SELECT r.id FROM reports r WHERE " + whereSql + " ORDER BY " + orderBy(criteria.sort(), tsQuery)
                + " LIMIT :limit OFFSET :offset";
        return new IdPage(jdbc.queryForList(sql, params, Long.class), total);
    }

    private static String orderBy(ReportSearchCriteria.Sort sort, String tsQuery) {
        return switch (sort) {
            case OLDEST -> "r.created_at ASC, r.id ASC";
            case RECENTLY_OCCURRED -> "r.occurred_at DESC, r.id DESC";
            case RELEVANCE -> tsQuery == null
                    ? "r.created_at DESC, r.id DESC"
                    : "ts_rank(r.search_vector, to_tsquery('english', :tsq)) DESC, r.created_at DESC, r.id DESC";
            case NEWEST -> "r.created_at DESC, r.id DESC";
        };
    }

    /**
     * Converts free text into a safe prefix tsquery: "blue wal" → {@code blue:* & wal:*}. Only
     * letters and digits survive, so user input can never inject tsquery operators.
     */
    static String toPrefixTsQuery(String query) {
        if (query == null) {
            return null;
        }
        List<String> terms = java.util.Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(t -> !t.isBlank())
                .distinct()
                .limit(MAX_TERMS)
                .toList();
        if (terms.isEmpty()) {
            return null;
        }
        return terms.stream().map(t -> t + ":*").collect(Collectors.joining(" & "));
    }
}
