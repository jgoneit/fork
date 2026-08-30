package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ApplicationModuleTest(mode = ApplicationModuleTest.BootstrapMode.DIRECT_DEPENDENCIES)
@Testcontainers
class TravelPlanPersistenceIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL =
            new PostgreSQLContainer("postgres:18.4-alpine");

    @Autowired
    private TravelPlanFacade plans;

    @Autowired
    private PlaceCatalog places;

    @Autowired
    private TravelPlanRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void persistsReordersAndMovesAPlanAgainstPostgresql() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        PlaceDetails place = places.register(new RegisterPlaceCommand(
                "Gyeongbokgung",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        ));
        TravelPlanResult created = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                3
        ));

        TravelPlanResult firstAdd = plans.addPlanItem(new AddPlanItemCommand(
                ownerId,
                created.planId(),
                created.version(),
                2,
                place.id(),
                LocalTime.of(9, 30),
                "First"
        ));
        TravelPlanResult secondAdd = plans.addPlanItem(new AddPlanItemCommand(
                ownerId,
                created.planId(),
                firstAdd.version(),
                2,
                place.id(),
                LocalTime.of(11, 0),
                "Second"
        ));
        List<PlanItemId> reversed = secondAdd.days().get(1).items().reversed().stream()
                .map(PlanItemResult::itemId)
                .toList();

        TravelPlanResult reordered = plans.reorderPlanItems(new ReorderPlanItemsCommand(
                ownerId,
                created.planId(),
                secondAdd.version(),
                2,
                reversed
        ));
        TravelPlanResult moved = plans.changeStartDate(new ChangeStartDateCommand(
                ownerId,
                created.planId(),
                reordered.version(),
                LocalDate.of(2028, 3, 10)
        ));

        assertThat(reordered.days().get(1).items())
                .extracting(PlanItemResult::itemId)
                .containsExactlyElementsOf(reversed);
        assertThat(moved.days())
                .extracting(TravelDayResult::date)
                .containsExactly(
                        LocalDate.of(2028, 3, 10),
                        LocalDate.of(2028, 3, 11),
                        LocalDate.of(2028, 3, 12)
                );
        assertThat(moved.days().get(1).items())
                .extracting(PlanItemResult::note)
                .containsExactly("Second", "First");
        assertThat(plans.get(ownerId, created.planId())).isEqualTo(moved);
    }

    @Test
    void rejectsAStaleOptimisticPrecondition() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        TravelPlanResult created = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                1
        ));
        TravelPlanResult changed = plans.changeStartDate(new ChangeStartDateCommand(
                ownerId,
                created.planId(),
                created.version(),
                LocalDate.of(2028, 3, 1)
        ));

        assertThat(changed.version()).isGreaterThan(created.version());
        assertThatThrownBy(() -> plans.changeStartDate(new ChangeStartDateCommand(
                ownerId,
                created.planId(),
                created.version(),
                LocalDate.of(2028, 3, 2)
        )))
                .isInstanceOf(io.github.jgoneit.fork.planning.internal.PlanningException.class)
                .satisfies(exception -> assertThat(
                        ((io.github.jgoneit.fork.planning.internal.PlanningException) exception)
                                .kind()
                ).isEqualTo(
                        io.github.jgoneit.fork.planning.internal.PlanningException.Kind
                                .PRECONDITION_FAILED
                ));
    }

    @Test
    void roundTripsExtendedYearsAndRejectsInfiniteDatabaseDates() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        TravelPlanResult created = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Relative itinerary",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(10_000, 1, 1),
                2
        ));

        assertThat(plans.get(ownerId, created.planId()).startDate())
                .isEqualTo(LocalDate.of(10_000, 1, 1));

        TravelPlanResult lowerBoundary = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Lower persistence boundary",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(1, 1, 1),
                1
        ));
        assertThat(plans.get(ownerId, lowerBoundary.planId()).startDate())
                .isEqualTo(LocalDate.of(1, 1, 1));

        TravelPlanResult moved = plans.changeStartDate(new ChangeStartDateCommand(
                ownerId,
                created.planId(),
                created.version(),
                LocalDate.of(10_001, 12, 31)
        ));
        assertThat(plans.get(ownerId, created.planId()).startDate())
                .isEqualTo(LocalDate.of(10_001, 12, 31));

        TravelPlanResult upperBoundary = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Persistence boundary",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(5_874_897, 12, 31),
                1
        ));
        assertThat(plans.get(ownerId, upperBoundary.planId()).startDate())
                .isEqualTo(LocalDate.of(5_874_897, 12, 31));

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE travel_plans SET start_date = 'infinity'::date WHERE id = ?",
                moved.planId().value()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesConcurrentCreationRetriesAndPersistsOneMapping() throws Exception {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        String idempotencyKey = "plan-concurrent-" + UUID.randomUUID();
        CreateTravelPlanCommand command = new CreateTravelPlanCommand(
                ownerId,
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        );

        List<CreateTravelPlanResult> results = concurrently(
                () -> plans.create(command, idempotencyKey)
        );

        assertThat(results).extracting(CreateTravelPlanResult::created)
                .containsExactlyInAnyOrder(true, false);
        assertThat(results).extracting(result -> result.plan().planId())
                .containsOnly(results.getFirst().plan().planId());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM travel_plans WHERE id = ?",
                Integer.class,
                results.getFirst().plan().planId().value()
        )).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                """
                SELECT count(*)
                FROM plan_creation_requests
                WHERE owner_id = ? AND idempotency_key = ?
                """,
                Integer.class,
                ownerId.value(),
                idempotencyKey
        )).isEqualTo(1);

        assertThatThrownBy(() -> plans.create(new CreateTravelPlanCommand(
                ownerId,
                "A different plan",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        ), idempotencyKey))
                .isInstanceOf(io.github.jgoneit.fork.planning.internal.PlanningException.class)
                .satisfies(exception -> assertThat(
                        ((io.github.jgoneit.fork.planning.internal.PlanningException) exception)
                                .code()
                ).isEqualTo("idempotency_key_conflict"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsOneOfTwoConcurrentJpaUpdatesWithOptimisticLocking() throws Exception {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        TravelPlanResult created = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Concurrent edits",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2030, 1, 1),
                1
        ));
        CountDownLatch loaded = new CountDownLatch(2);
        CountDownLatch update = new CountDownLatch(1);

        Callable<Throwable> firstUpdate = concurrentUpdate(
                ownerId,
                created.planId(),
                LocalDate.of(2030, 2, 1),
                loaded,
                update
        );
        Callable<Throwable> secondUpdate = concurrentUpdate(
                ownerId,
                created.planId(),
                LocalDate.of(2030, 3, 1),
                loaded,
                update
        );

        List<Throwable> outcomes;
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Throwable> first = executor.submit(firstUpdate);
            Future<Throwable> second = executor.submit(secondUpdate);
            assertThat(loaded.await(10, TimeUnit.SECONDS)).isTrue();
            update.countDown();
            outcomes = java.util.Arrays.asList(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            );
        }

        assertThat(outcomes).filteredOn(java.util.Objects::isNull).hasSize(1);
        assertThat(outcomes)
                .filteredOn(java.util.Objects::nonNull)
                .singleElement()
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    private Callable<Throwable> concurrentUpdate(
            OwnerId ownerId,
            TravelPlanId planId,
            LocalDate newStartDate,
            CountDownLatch loaded,
            CountDownLatch update
    ) {
        return () -> {
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    TravelPlan plan = repository.findByIdAndOwnerId(
                                    planId.value(),
                                    ownerId.value()
                            )
                            .orElseThrow();
                    loaded.countDown();
                    await(update);
                    plan.changeStartDate(
                            newStartDate,
                            Instant.parse("2030-01-02T00:00:00Z")
                    );
                    repository.saveAndFlush(plan);
                });
                return null;
            } catch (Throwable exception) {
                return exception;
            }
        };
    }

    private static <T> List<T> concurrently(Callable<T> request) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<T> synchronizedRequest = () -> {
            ready.countDown();
            await(start);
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

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("concurrent update did not start");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("concurrent update was interrupted", exception);
        }
    }
}
