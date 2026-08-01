package io.github.jgoneit.fork.places;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ApplicationModuleTest
@Testcontainers
class PlacePersistenceIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL =
            new PostgreSQLContainer("postgres:18.4-alpine");

    @Autowired
    private PlaceCatalog places;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void appliesTheMigrationAndRoundTripsAPlaceThroughJpa() {
        PlaceDetails registered = places.register(new RegisterPlaceCommand(
                "Gyeongbokgung Palace",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        ));

        PlaceDetails reloaded = places.get(registered.id());

        assertThat(reloaded).isEqualTo(registered);
        assertThat(reloaded.createdAt()).isEqualTo(reloaded.createdAt().truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    void databaseRejectsAnIncompleteCoordinatePair() {
        assertThatThrownBy(() -> jdbc.update(
                """
                INSERT INTO places (
                    id,
                    name,
                    latitude,
                    longitude,
                    lock_version,
                    created_at,
                    updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                "Invalid place",
                new BigDecimal("37.5"),
                null,
                0L,
                Timestamp.from(Instant.parse("2026-07-29T01:02:03Z")),
                Timestamp.from(Instant.parse("2026-07-29T01:02:03Z"))
        ))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_places_coordinates_pair");
    }
}
