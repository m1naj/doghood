package com.doghood.places.repo;

import com.doghood.places.service.PlaceSearchCriteria;
import com.doghood.places.service.PlaceSearchCriteria.AttributeFilter;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Read-only PostGIS nearby search. Coordinates are used only inside the query
 * and are never persisted or logged. The database is expected to hold a small
 * curated set of places in one city; the GIST index on location serves ST_DWithin.
 */
@Repository
public class PlaceSearchRepository {

    private static final String SEARCH_POINT =
            "ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography";
    private static final String PUBLIC_STATUSES =
            "('USER_SUBMITTED', 'BUSINESS_CLAIMED', 'MODERATOR_VERIFIED')";

    private final NamedParameterJdbcTemplate jdbc;

    public PlaceSearchRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record SearchHit(UUID id, double distanceMeters) {
    }

    public record SearchPage(List<SearchHit> hits, long total) {
    }

    public SearchPage search(PlaceSearchCriteria criteria, UUID categoryId, boolean includeDemo) {
        StringBuilder from = new StringBuilder("""
                FROM places p
                WHERE p.verification_status IN %s
                  AND ST_DWithin(p.location, %s, :radiusMeters)
                """.formatted(PUBLIC_STATUSES, SEARCH_POINT));

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("lat", criteria.lat())
                .addValue("lon", criteria.lon())
                .addValue("radiusMeters", criteria.radiusMeters());

        if (!includeDemo) {
            from.append(" AND p.is_demo = false");
        }
        if (categoryId != null) {
            from.append(" AND p.category_id = :categoryId");
            params.addValue("categoryId", categoryId);
        }
        if (criteria.onlyVerified()) {
            from.append(" AND p.verification_status = 'MODERATOR_VERIFIED'");
        }
        if (criteria.query() != null) {
            from.append(" AND (p.name ILIKE :query ESCAPE '\\' OR p.address ILIKE :query ESCAPE '\\')");
            params.addValue("query", "%" + escapeLike(criteria.query()) + "%");
        }
        int index = 0;
        for (AttributeFilter filter : criteria.attributes()) {
            from.append(" AND EXISTS (SELECT 1 FROM place_attributes pa")
                    .append(" WHERE pa.place_id = p.id")
                    .append(" AND pa.attribute_key = :attributeKey").append(index)
                    .append(" AND pa.attribute_value = :attributeValue").append(index)
                    .append(")");
            params.addValue("attributeKey" + index, filter.key().name());
            params.addValue("attributeValue" + index, filter.value());
            index++;
        }

        Long total = jdbc.queryForObject("SELECT count(*) " + from, params, Long.class);

        String itemsSql = "SELECT p.id, ST_Distance(p.location, " + SEARCH_POINT + ") AS distance_m "
                + from
                + " ORDER BY distance_m ASC, p.name ASC, p.id ASC LIMIT :limit OFFSET :offset";
        params.addValue("limit", criteria.limit());
        params.addValue("offset", criteria.offset());

        List<SearchHit> hits = jdbc.query(itemsSql, params, (rs, rowNum) -> new SearchHit(
                rs.getObject("id", UUID.class),
                rs.getDouble("distance_m")
        ));
        return new SearchPage(hits, total == null ? 0 : total);
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
