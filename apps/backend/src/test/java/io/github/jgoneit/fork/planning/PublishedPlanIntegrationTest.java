package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ApplicationModuleTest(mode = ApplicationModuleTest.BootstrapMode.DIRECT_DEPENDENCIES)
@Testcontainers
class PublishedPlanIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL =
            new PostgreSQLContainer("postgres:18.4-alpine");

    @Autowired
    private TravelPlanFacade plans;

    @Autowired
    private SharedPlanFacade sharedPlans;

    @Autowired
    private PlaceCatalog places;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void publishesForksAndPreservesImmediateAndRootLineage() {
        OwnerId author = new OwnerId(UUID.randomUUID());
        OwnerId remixer = new OwnerId(UUID.randomUUID());
        OwnerId secondRemixer = new OwnerId(UUID.randomUUID());
        PlaceDetails palace = places.register(new RegisterPlaceCommand(
                "Gyeongbokgung",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        ));
        TravelPlanResult draft = plans.create(new CreateTravelPlanCommand(
                author,
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        ));
        TravelPlanResult authored = plans.addPlanItem(new AddPlanItemCommand(
                author,
                draft.planId(),
                draft.version(),
                2,
                palace.id(),
                LocalTime.of(9, 30),
                "Palace"
        ));

        PublishTravelPlanResult firstPublish = sharedPlans.publish(
                new PublishTravelPlanCommand(
                        author,
                        authored.planId(),
                        authored.version()
                )
        );
        PublishTravelPlanResult publishReplay = sharedPlans.publish(
                new PublishTravelPlanCommand(
                        author,
                        authored.planId(),
                        authored.version()
                )
        );

        assertThat(firstPublish.created()).isTrue();
        assertThat(publishReplay.created()).isFalse();
        assertThat(publishReplay.publication()).isEqualTo(firstPublish.publication());
        assertThat(firstPublish.publication().sourceAttribution()).isNull();
        assertThat(sharedPlans.getShared(firstPublish.publication().shareToken()))
                .isEqualTo(firstPublish.publication());

        plans.changeStartDate(new ChangeStartDateCommand(
                author,
                authored.planId(),
                authored.version(),
                LocalDate.of(2028, 3, 10)
        ));
        PublishedPlanResult stillShared = sharedPlans.getShared(
                firstPublish.publication().shareToken()
        );
        assertThat(stillShared.plan().startDate()).isEqualTo(LocalDate.of(2028, 2, 28));
        assertThat(stillShared.plan().days().get(1).items().getFirst().note())
                .isEqualTo("Palace");

        ForkTravelPlanCommand forkCommand = new ForkTravelPlanCommand(
                remixer,
                firstPublish.publication().shareToken(),
                LocalDate.of(2029, 4, 5),
                "remix-seoul"
        );
        ForkedTravelPlanResult forked = sharedPlans.fork(forkCommand);
        ForkedTravelPlanResult forkReplay = sharedPlans.fork(forkCommand);

        assertThat(forked.replayed()).isFalse();
        assertThat(forkReplay.replayed()).isTrue();
        assertThat(forkReplay.plan()).isEqualTo(forked.plan());
        assertThat(forked.plan().startDate()).isEqualTo(LocalDate.of(2029, 4, 5));
        assertThat(forked.plan().days())
                .extracting(TravelDayResult::date)
                .containsExactly(LocalDate.of(2029, 4, 5), LocalDate.of(2029, 4, 6));
        assertThat(forked.plan().days().get(1).items().getFirst().itemId())
                .isNotEqualTo(stillShared.plan().days().get(1).items().getFirst().itemId());
        assertThat(forked.plan().sourceAttribution().immediate())
                .isEqualTo(forked.plan().sourceAttribution().root());
        assertThat(forked.plan().sourceAttribution().root().publicationId())
                .isEqualTo(firstPublish.publication().publicationId());
        assertThat(plans.get(remixer, forked.plan().planId()).sourceAttribution())
                .isEqualTo(forked.plan().sourceAttribution());

        assertThatThrownBy(() -> sharedPlans.fork(new ForkTravelPlanCommand(
                remixer,
                firstPublish.publication().shareToken(),
                LocalDate.of(2030, 1, 1),
                "remix-seoul"
        )))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException conflict = (PlanningException) exception;
                    assertThat(conflict.kind()).isEqualTo(PlanningException.Kind.CONFLICT);
                    assertThat(conflict.code()).isEqualTo("idempotency_key_conflict");
                });

        TravelPlanResult editedFork = plans.addPlanItem(new AddPlanItemCommand(
                remixer,
                forked.plan().planId(),
                forked.plan().version(),
                1,
                palace.id(),
                LocalTime.of(12, 15),
                "Independent edit"
        ));
        PublishTravelPlanResult reShared = sharedPlans.publish(new PublishTravelPlanCommand(
                remixer,
                editedFork.planId(),
                editedFork.version()
        ));

        assertThat(reShared.publication().sourceAttribution().immediate().publicationId())
                .isEqualTo(firstPublish.publication().publicationId());
        assertThat(reShared.publication().sourceAttribution().root().publicationId())
                .isEqualTo(firstPublish.publication().publicationId());

        ForkedTravelPlanResult forkOfFork = sharedPlans.fork(new ForkTravelPlanCommand(
                secondRemixer,
                reShared.publication().shareToken(),
                LocalDate.of(2031, 6, 1),
                "remix-seoul"
        ));

        assertThat(forkOfFork.plan().sourceAttribution().immediate().publicationId())
                .isEqualTo(reShared.publication().publicationId());
        assertThat(forkOfFork.plan().sourceAttribution().root().publicationId())
                .isEqualTo(firstPublish.publication().publicationId());
        assertThat(forkOfFork.plan().days().getFirst().items().getFirst().note())
                .isEqualTo("Independent edit");
        assertThat(sharedPlans.getShared(firstPublish.publication().shareToken()))
                .isEqualTo(stillShared);
    }

    @Test
    void roundTripsExtendedYearsAcrossPublicationAndFork() {
        OwnerId author = new OwnerId(UUID.randomUUID());
        OwnerId remixer = new OwnerId(UUID.randomUUID());
        PlaceDetails place = places.register(new RegisterPlaceCommand(
                "Extended-year place",
                null,
                null,
                null
        ));
        TravelPlanResult draft = plans.create(new CreateTravelPlanCommand(
                author,
                "Relative itinerary",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(10_000, 1, 1),
                2
        ));
        TravelPlanResult authored = plans.addPlanItem(new AddPlanItemCommand(
                author,
                draft.planId(),
                draft.version(),
                1,
                place.id(),
                null,
                null
        ));

        PublishTravelPlanResult published = sharedPlans.publish(new PublishTravelPlanCommand(
                author,
                authored.planId(),
                authored.version()
        ));
        PublishedPlanResult shared = sharedPlans.getShared(
                published.publication().shareToken()
        );

        assertThat(shared.plan().startDate()).isEqualTo(LocalDate.of(10_000, 1, 1));
        assertThat(shared.plan().days())
                .extracting(TravelDayResult::date)
                .containsExactly(
                        LocalDate.of(10_000, 1, 1),
                        LocalDate.of(10_000, 1, 2)
                );

        ForkedTravelPlanResult forked = sharedPlans.fork(new ForkTravelPlanCommand(
                remixer,
                published.publication().shareToken(),
                LocalDate.of(10_001, 12, 31),
                "extended-year-fork"
        ));

        assertThat(forked.plan().startDate()).isEqualTo(LocalDate.of(10_001, 12, 31));
        assertThat(forked.plan().days())
                .extracting(TravelDayResult::date)
                .containsExactly(
                        LocalDate.of(10_001, 12, 31),
                        LocalDate.of(10_002, 1, 1)
                );
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesConcurrentPublicationAndForkIdempotency() throws Exception {
        OwnerId author = new OwnerId(UUID.randomUUID());
        OwnerId remixer = new OwnerId(UUID.randomUUID());
        PlaceDetails place = places.register(new RegisterPlaceCommand(
                "Concurrent place",
                null,
                null,
                null
        ));
        TravelPlanResult draft = plans.create(new CreateTravelPlanCommand(
                author,
                "Concurrent publication",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2032, 1, 1),
                1
        ));
        TravelPlanResult editable = plans.addPlanItem(new AddPlanItemCommand(
                author,
                draft.planId(),
                draft.version(),
                1,
                place.id(),
                null,
                null
        ));
        PublishTravelPlanCommand publishCommand = new PublishTravelPlanCommand(
                author,
                editable.planId(),
                editable.version()
        );

        List<PublishTravelPlanResult> publications = concurrently(
                () -> sharedPlans.publish(publishCommand)
        );

        assertThat(publications)
                .extracting(result -> result.publication().publicationId())
                .containsOnly(publications.getFirst().publication().publicationId());
        assertThat(publications)
                .filteredOn(PublishTravelPlanResult::created)
                .hasSize(1);
        assertThat(jdbc.queryForObject(
                """
                SELECT count(*)
                FROM plan_publications
                WHERE source_plan_id = ? AND source_content_revision = ?
                """,
                Integer.class,
                editable.planId().value(),
                editable.contentRevision()
        )).isEqualTo(1);

        ForkTravelPlanCommand forkCommand = new ForkTravelPlanCommand(
                remixer,
                publications.getFirst().publication().shareToken(),
                LocalDate.of(2033, 2, 2),
                "concurrent-fork"
        );

        List<ForkedTravelPlanResult> forks = concurrently(
                () -> sharedPlans.fork(forkCommand)
        );

        assertThat(forks)
                .extracting(result -> result.plan().planId())
                .containsOnly(forks.getFirst().plan().planId());
        assertThat(forks)
                .filteredOn(ForkedTravelPlanResult::replayed)
                .hasSize(1);
        assertThat(jdbc.queryForObject(
                """
                SELECT count(*)
                FROM plan_fork_requests
                WHERE owner_id = ? AND idempotency_key = ?
                """,
                Integer.class,
                remixer.value(),
                "concurrent-fork"
        )).isEqualTo(1);
    }

    private static <T> List<T> concurrently(Callable<T> operation) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<T> coordinated = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("concurrent operation did not start");
                }
                return operation.call();
            };
            Future<T> first = executor.submit(coordinated);
            Future<T> second = executor.submit(coordinated);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            );
        }
    }
}
