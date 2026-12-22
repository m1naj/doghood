package com.doghood.places.service;

import com.doghood.places.api.exception.InvalidPlaceFilterException;
import com.doghood.places.service.PlaceSearchCriteria.AttributeFilter;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlaceSearchCriteriaTest {

    @Test
    void parsesValidCriteriaWithDefaultsAndNormalizesFilters() {
        PlaceSearchCriteria criteria = PlaceSearchCriteria.from(
                " 55.751244 ",
                "37.618423",
                null,
                null,
                "  парк ",
                List.of("dogs_allowed:yes", " WATER_BOWL : yes "),
                "true",
                null,
                null
        );

        assertThat(criteria.lat()).isEqualTo(55.751244);
        assertThat(criteria.lon()).isEqualTo(37.618423);
        assertThat(criteria.radiusMeters()).isEqualTo(PlaceSearchCriteria.DEFAULT_RADIUS_METERS);
        assertThat(criteria.categorySlug()).isNull();
        assertThat(criteria.query()).isEqualTo("парк");
        assertThat(criteria.attributes()).containsExactly(
                new AttributeFilter(com.doghood.places.domain.PlaceAttributeKey.DOGS_ALLOWED, "YES"),
                new AttributeFilter(com.doghood.places.domain.PlaceAttributeKey.WATER_BOWL, "YES")
        );
        assertThat(criteria.attributes().get(0).asQueryValue()).isEqualTo("DOGS_ALLOWED:YES");
        assertThat(criteria.onlyVerified()).isTrue();
        assertThat(criteria.limit()).isEqualTo(PlaceSearchCriteria.DEFAULT_LIMIT);
        assertThat(criteria.offset()).isZero();
    }

    @Test
    void parsesExplicitBoundsAndBlankOptionalValues() {
        PlaceSearchCriteria criteria = PlaceSearchCriteria.from(
                "-90",
                "180",
                "50000",
                " CAFE ",
                "   ",
                null,
                "false",
                "50",
                "10000"
        );

        assertThat(criteria.lat()).isEqualTo(-90);
        assertThat(criteria.lon()).isEqualTo(180);
        assertThat(criteria.radiusMeters()).isEqualTo(50_000);
        assertThat(criteria.categorySlug()).isEqualTo("cafe");
        assertThat(criteria.query()).isNull();
        assertThat(criteria.attributes()).isEmpty();
        assertThat(criteria.onlyVerified()).isFalse();
        assertThat(criteria.limit()).isEqualTo(50);
        assertThat(criteria.offset()).isEqualTo(10_000);
    }

    @Test
    void rejectsInvalidFiltersWithoutEchoingValues() {
        List<Runnable> invalidInputs = List.of(
                () -> parse(null, "37.6", null, null, null, null, null, null, null),
                () -> parse("55.7", null, null, null, null, null, null, null, null),
                () -> parse("90.1", "37.6", null, null, null, null, null, null, null),
                () -> parse("-90.1", "37.6", null, null, null, null, null, null, null),
                () -> parse("abc", "37.6", null, null, null, null, null, null, null),
                () -> parse("NaN", "37.6", null, null, null, null, null, null, null),
                () -> parse("55.7", "180.1", null, null, null, null, null, null, null),
                () -> parse("55.7", "37.6", "99", null, null, null, null, null, null),
                () -> parse("55.7", "37.6", "50001", null, null, null, null, null, null),
                () -> parse("55.7", "37.6", "abc", null, null, null, null, null, null),
                () -> parse("55.7", "37.6", null, null, null, null, null, "0", null),
                () -> parse("55.7", "37.6", null, null, null, null, null, "51", null),
                () -> parse("55.7", "37.6", null, null, null, null, null, "2.5", null),
                () -> parse("55.7", "37.6", null, null, null, null, null, null, "-1"),
                () -> parse("55.7", "37.6", null, null, null, null, "maybe", null, null),
                () -> parse("55.7", "37.6", null, "bad!", null, null, null, null, null),
                () -> parse("55.7", "37.6", null, "a".repeat(33), null, null, null, null, null),
                () -> parse("55.7", "37.6", null, null, "a", null, null, null, null),
                () -> parse("55.7", "37.6", null, null, "q".repeat(101), null, null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of("DOGS_ALLOWED"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of(":YES"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of("DOGS_ALLOWED:"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of("DOGS_ALLOWED:MAYBE"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of("UNKNOWN:YES"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of("DOGS_ALLOWED:YES:EXTRA"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null,
                        List.of("DOGS_ALLOWED:YES", "DOGS_ALLOWED:NO"), null, null, null),
                () -> parse("55.7", "37.6", null, null, null, List.of(" "), null, null, null),
                () -> parse("55.7", "37.6", null, null, null,
                        Arrays.asList((String) null), null, null, null)
        );

        for (Runnable invalid : invalidInputs) {
            assertThatThrownBy(invalid::run)
                    .isInstanceOf(InvalidPlaceFilterException.class)
                    .hasMessage("Place search filters are invalid");
        }
    }

    private static PlaceSearchCriteria parse(
            String lat,
            String lon,
            String radius,
            String category,
            String query,
            List<String> attributes,
            String onlyVerified,
            String limit,
            String offset
    ) {
        return PlaceSearchCriteria.from(
                lat, lon, radius, category, query, attributes, onlyVerified, limit, offset
        );
    }
}
