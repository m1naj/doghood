package com.doghood.places.service;

import com.doghood.identity.repo.CityRepository;
import com.doghood.places.domain.AttributeSource;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceAttribute;
import com.doghood.places.domain.PlaceAttributeKey;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.domain.PlaceSource;
import com.doghood.places.domain.PlaceVerificationStatus;
import com.doghood.places.repo.PlaceAttributeRepository;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Seeds a handful of explicitly labelled demo places into the Москва test city
 * so the search UI can be exercised locally. They are not real places: names and
 * addresses are prefixed as demo, verification is only USER_SUBMITTED, there is
 * no verification date, opening hours or contact data, and the flag
 * {@code doghood.places.demo-fixtures-enabled=false} hides and stops seeding them.
 */
@Component
public class DemoPlacesSeeder implements ApplicationRunner {

    private static final UUID DEMO_CITY_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private final boolean enabled;
    private final CityRepository cities;
    private final PlaceRepository places;
    private final PlaceCategoryRepository categories;
    private final PlaceAttributeRepository attributes;

    public DemoPlacesSeeder(
            @Value("${doghood.places.demo-fixtures-enabled:true}") boolean enabled,
            CityRepository cities,
            PlaceRepository places,
            PlaceCategoryRepository categories,
            PlaceAttributeRepository attributes
    ) {
        this.enabled = enabled;
        this.cities = cities;
        this.places = places;
        this.categories = categories;
        this.attributes = attributes;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        // Demo fixtures live in the Москва test city only when this flag is on.
        // They are synthetic demo cards, not claims about real Moscow businesses.
        if (!cities.existsById(DEMO_CITY_ID)) {
            return;
        }

        seed(
                UUID.fromString("d0000000-0000-4000-8000-000000000001"),
                "park",
                "Демо-парк «Зелёная аллея»",
                "Демо-адрес: Зелёная аллея, 1",
                55.7536,
                37.6215,
                "Демонстрационная карточка парка для проверки поиска. Не является реальным местом.",
                "Демо-правила: выгул на поводке; в специально отмеченной зоне — без поводка.",
                attributes(
                        PlaceAttributeKey.DOGS_ALLOWED, "YES",
                        PlaceAttributeKey.OFF_LEASH, "DESIGNATED_AREA",
                        PlaceAttributeKey.WATER_BOWL, "YES",
                        PlaceAttributeKey.ENTRY_FEE, "FREE",
                        PlaceAttributeKey.MUZZLE_REQUIRED, "NO"
                )
        );
        seed(
                UUID.fromString("d0000000-0000-4000-8000-000000000002"),
                "dog_area",
                "Демо-площадка для выгула",
                "Демо-адрес: Площадочный проезд, 2",
                55.7480,
                37.6150,
                "Демонстрационная карточка площадки для выгула. Не является реальным местом.",
                "Демо-правила: на территории площадки собаку можно отпустить с поводка; уберите за питомцем.",
                attributes(
                        PlaceAttributeKey.DOGS_ALLOWED, "YES",
                        PlaceAttributeKey.OFF_LEASH, "ALLOWED",
                        PlaceAttributeKey.WATER_BOWL, "YES",
                        PlaceAttributeKey.ENTRY_FEE, "FREE",
                        PlaceAttributeKey.MUZZLE_REQUIRED, "NO"
                )
        );
        seed(
                UUID.fromString("d0000000-0000-4000-8000-000000000003"),
                "cafe",
                "Демо-кафе «Тёплая лапа»",
                "Демо-адрес: Кафельный переулок, 3",
                55.7552,
                37.6108,
                "Демонстрационная карточка кафе для проверки поиска. Не является реальным местом.",
                "Демо-правила: с собакой можно на террасе; в зал — только в переноске.",
                attributes(
                        PlaceAttributeKey.DOGS_ALLOWED, "YES",
                        PlaceAttributeKey.OFF_LEASH, "NOT_ALLOWED",
                        PlaceAttributeKey.WATER_BOWL, "YES",
                        PlaceAttributeKey.TERRACE_ALLOWED, "YES",
                        PlaceAttributeKey.APPOINTMENT_REQUIRED, "NO"
                )
        );
        seed(
                UUID.fromString("d0000000-0000-4000-8000-000000000004"),
                "shop",
                "Демо-зоомагазин «Полная миска»",
                "Демо-адрес: Витринная улица, 4",
                55.7468,
                37.6260,
                "Демонстрационная карточка зоомагазина для проверки поиска. Не является реальным местом.",
                "Демо-правила: вход с собакой на поводке; вода для собак не предусмотрена.",
                attributes(
                        PlaceAttributeKey.DOGS_ALLOWED, "YES",
                        PlaceAttributeKey.OFF_LEASH, "NOT_ALLOWED",
                        PlaceAttributeKey.WATER_BOWL, "NO",
                        PlaceAttributeKey.ENTRY_FEE, "FREE"
                )
        );
        seed(
                UUID.fromString("d0000000-0000-4000-8000-000000000005"),
                "grooming",
                "Демо-груминг «Чистый хвост»",
                "Демо-адрес: Расчёсанный бульвар, 5",
                55.7585,
                37.6300,
                "Демонстрационная карточка груминга для проверки поиска. Не является реальным местом.",
                "Демо-правила: приём по предварительной записи; собака входит на поводке.",
                attributes(
                        PlaceAttributeKey.DOGS_ALLOWED, "YES",
                        PlaceAttributeKey.OFF_LEASH, "NOT_ALLOWED",
                        PlaceAttributeKey.APPOINTMENT_REQUIRED, "YES",
                        PlaceAttributeKey.MUZZLE_REQUIRED, "NO"
                )
        );
    }

    private void seed(
            UUID id,
            String categorySlug,
            String name,
            String address,
            double lat,
            double lon,
            String description,
            String visitingRules,
            Map<PlaceAttributeKey, String> placeAttributes
    ) {
        if (places.existsById(id)) {
            return;
        }
        PlaceCategory category = categories.findBySlug(categorySlug)
                .orElseThrow(() -> new IllegalStateException("Missing seeded place category: " + categorySlug));
        Instant now = Instant.now();
        places.save(new Place(
                id,
                DEMO_CITY_ID,
                category.getId(),
                name,
                address,
                lat,
                lon,
                description,
                visitingRules,
                null,
                null,
                null,
                PlaceSource.DEMO_FIXTURE,
                PlaceVerificationStatus.USER_SUBMITTED,
                null,
                null,
                true,
                null,
                now,
                now
        ));
        attributes.saveAll(placeAttributes.entrySet().stream()
                .map(entry -> new PlaceAttribute(
                        UUID.randomUUID(),
                        id,
                        entry.getKey(),
                        entry.getValue(),
                        AttributeSource.DEMO_FIXTURE,
                        now
                ))
                .toList());
    }

    private static Map<PlaceAttributeKey, String> attributes(Object... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("Attribute pairs expected");
        }
        Map<PlaceAttributeKey, String> result = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            result.put((PlaceAttributeKey) pairs[index], (String) pairs[index + 1]);
        }
        return result;
    }
}
