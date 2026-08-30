package io.github.jgoneit.fork.places;

import io.github.jgoneit.fork.places.internal.application.PlaceRegistrationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesConcurrentRegistrationRetriesAndPersistsOneMapping() throws Exception {
        String idempotencyKey = "place-concurrent-" + UUID.randomUUID();
        RegisterPlaceCommand command = new RegisterPlaceCommand(
                "Gyeongbokgung Palace",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        );

        List<RegisterPlaceResult> results = concurrently(
                () -> places.register(command, idempotencyKey)
        );

        assertThat(results).extracting(RegisterPlaceResult::created)
                .containsExactlyInAnyOrder(true, false);
        assertThat(results).extracting(result -> result.place().id())
                .containsOnly(results.getFirst().place().id());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM places WHERE id = ?",
                Integer.class,
                results.getFirst().place().id().value()
        )).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM place_registration_requests WHERE idempotency_key = ?",
                Integer.class,
                idempotencyKey
        )).isEqualTo(1);

        assertThatThrownBy(() -> places.register(
                new RegisterPlaceCommand("A different place", null, null, null),
                idempotencyKey
        ))
                .isInstanceOf(PlaceRegistrationException.class)
                .satisfies(exception -> assertThat(
                        ((PlaceRegistrationException) exception).code()
                ).isEqualTo("idempotency_key_conflict"));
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

    private static <T> List<T> concurrently(Callable<T> request) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<T> synchronizedRequest = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("concurrent registration did not start");
            }
            return request.call();
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<T> first = executor.submit(synchronizedRequest);
            Future<T> second = executor.submit(synchronizedRequest);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            );
        }
    }
}
