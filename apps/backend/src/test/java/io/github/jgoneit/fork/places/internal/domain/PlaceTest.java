package io.github.jgoneit.fork.places.internal.domain;

import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlaceTest {

    private static final Instant REGISTERED_AT = Instant.parse("2026-07-29T01:02:03Z");

    @Test
    void createsAStablePlaceSnapshotWithUtcInstants() {
        PlaceId placeId = new PlaceId(UUID.fromString("8b88aefa-7597-4fe1-ae19-e689826f4b9e"));

        Place place = Place.register(
                placeId,
                "Gyeongbokgung Palace",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041"),
                REGISTERED_AT
        );

        PlaceDetails details = place.toDetails();
        assertThat(details.id()).isEqualTo(placeId);
        assertThat(details.name()).isEqualTo("Gyeongbokgung Palace");
        assertThat(details.createdAt()).isEqualTo(REGISTERED_AT);
        assertThat(details.updatedAt()).isEqualTo(REGISTERED_AT);
    }

    @Test
    void rejectsAPartialCoordinatePairAtTheDomainBoundary() {
        assertThatThrownBy(() -> Place.register(
                PlaceId.random(),
                "Gyeongbokgung Palace",
                null,
                new BigDecimal("37.579617"),
                null,
                REGISTERED_AT
        ))
                .isInstanceOf(InvalidPlaceException.class)
                .hasMessageContaining("both");
    }
}
