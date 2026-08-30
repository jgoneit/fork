package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanSummaryRow;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.domain.PlanCreationRequest;
import io.github.jgoneit.fork.planning.internal.persistence.PlanCreationRequestLock;
import io.github.jgoneit.fork.planning.internal.persistence.PlanCreationRequestRepository;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TravelPlanApplicationServiceTest {

    private static final Instant NOW = Instant.parse("2028-02-01T00:00:00Z");

    @Mock
    private TravelPlanRepository repository;

    @Mock
    private PlaceCatalog placeCatalog;

    @Mock
    private PlanCreationRequestRepository creationRequests;

    @Mock
    private PlanCreationRequestLock creationRequestLock;

    private TravelPlanApplicationService service;

    @BeforeEach
    void setUp() {
        service = new TravelPlanApplicationService(
                repository,
                placeCatalog,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void addsAnImmutablePlaceDisplaySnapshot() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        TravelPlan plan = plan(ownerId);
        PlaceId placeId = new PlaceId(UUID.randomUUID());
        PlaceDetails place = new PlaceDetails(
                placeId,
                "Gyeongbokgung",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041"),
                0,
                NOW,
                NOW
        );
        when(repository.findByIdAndOwnerId(plan.getId(), ownerId.value()))
                .thenReturn(Optional.of(plan));
        when(repository.saveAndFlush(plan)).thenReturn(plan);
        when(placeCatalog.get(placeId)).thenReturn(place);

        var result = service.addPlanItem(new AddPlanItemCommand(
                ownerId,
                new TravelPlanId(plan.getId()),
                0,
                1,
                placeId,
                LocalTime.of(10, 0),
                "Palace"
        ));

        assertThat(result.contentRevision()).isEqualTo(2);
        assertThat(result.days().getFirst().items().getFirst().placeSnapshot().name())
                .isEqualTo("Gyeongbokgung");
        assertThat(result.days().getFirst().items().getFirst().placeSnapshot().latitude())
                .isEqualByComparingTo("37.579617");
    }

    @Test
    void rejectsAStaleVersionBeforeLookingUpThePlace() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        TravelPlan plan = plan(ownerId);
        PlaceId placeId = new PlaceId(UUID.randomUUID());
        when(repository.findByIdAndOwnerId(plan.getId(), ownerId.value()))
                .thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> service.addPlanItem(new AddPlanItemCommand(
                ownerId,
                new TravelPlanId(plan.getId()),
                99,
                1,
                placeId,
                null,
                null
        )))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> assertThat(((PlanningException) exception).kind())
                        .isEqualTo(PlanningException.Kind.PRECONDITION_FAILED));

        verifyNoInteractions(placeCatalog);
    }

    @Test
    void savesANewPlanWithContiguousDays() {
        when(repository.saveAndFlush(any(TravelPlan.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        OwnerId ownerId = new OwnerId(UUID.randomUUID());

        var result = service.create(new io.github.jgoneit.fork.planning.CreateTravelPlanCommand(
                ownerId,
                "Leap trip",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                3
        ));

        assertThat(result.version()).isZero();
        assertThat(result.contentRevision()).isEqualTo(1);
        assertThat(result.days())
                .extracting(day -> day.dayNumber())
                .containsExactly(1, 2, 3);
        assertThat(result.days())
                .extracting(day -> day.date())
                .containsExactly(
                        LocalDate.of(2028, 2, 28),
                        LocalDate.of(2028, 2, 29),
                        LocalDate.of(2028, 3, 1)
                );
    }

    @Test
    void durablyReplaysTheSamePlanCreationAndRejectsAChangedPayload() {
        AtomicReference<TravelPlan> savedPlan = new AtomicReference<>();
        AtomicReference<PlanCreationRequest> savedRequest = new AtomicReference<>();
        when(creationRequests.findById(any())).thenAnswer(
                invocation -> Optional.ofNullable(savedRequest.get())
        );
        when(repository.saveAndFlush(any(TravelPlan.class))).thenAnswer(invocation -> {
            TravelPlan plan = invocation.getArgument(0);
            savedPlan.set(plan);
            return plan;
        });
        when(creationRequests.saveAndFlush(any(PlanCreationRequest.class)))
                .thenAnswer(invocation -> {
                    PlanCreationRequest request = invocation.getArgument(0);
                    savedRequest.set(request);
                    return request;
                });
        when(repository.findByIdAndOwnerIdForCoherentRead(any(UUID.class), any(UUID.class)))
                .thenAnswer(invocation -> Optional.ofNullable(savedPlan.get()));
        TravelPlanApplicationService idempotentService = idempotentService();
        OwnerId ownerId = new OwnerId(UUID.randomUUID());

        var first = idempotentService.create(new CreateTravelPlanCommand(
                ownerId,
                " Seoul weekend ",
                " Seoul ",
                " Asia/Seoul ",
                LocalDate.of(2028, 2, 28),
                2
        ), "plan-key");
        var replay = idempotentService.create(new CreateTravelPlanCommand(
                ownerId,
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        ), "plan-key");

        assertThat(first.created()).isTrue();
        assertThat(replay.created()).isFalse();
        assertThat(replay.plan()).isEqualTo(first.plan());
        assertThatThrownBy(() -> idempotentService.create(new CreateTravelPlanCommand(
                ownerId,
                "Changed weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        ), "plan-key"))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> assertThat(
                        ((PlanningException) exception).code()
                ).isEqualTo("idempotency_key_conflict"));
        verify(repository, times(1)).saveAndFlush(any(TravelPlan.class));
        verify(creationRequests, times(1)).saveAndFlush(any(PlanCreationRequest.class));
    }

    @Test
    void rejectsMissingOrOversizedPlanCreationKeysBeforePersistence() {
        TravelPlanApplicationService idempotentService = idempotentService();
        CreateTravelPlanCommand command = new CreateTravelPlanCommand(
                new OwnerId(UUID.randomUUID()),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        );

        assertThatThrownBy(() -> idempotentService.create(command, null))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> assertThat(
                        ((PlanningException) exception).code()
                ).isEqualTo("idempotency_key_required"));
        assertThatThrownBy(() -> idempotentService.create(command, "x".repeat(129)))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> assertThat(
                        ((PlanningException) exception).code()
                ).isEqualTo("invalid_idempotency_key"));
        verifyNoInteractions(creationRequests, creationRequestLock);
    }

    @Test
    void listsOnlyTheOwnersStableBoundedPlanPage() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        PageRequest page = PageRequest.of(0, 2);
        TravelPlanSummaryRow newest = new TravelPlanSummaryRow(
                UUID.fromString("20000000-0000-4000-8000-000000000001"),
                "Newest",
                "Seoul",
                LocalDate.of(2028, 2, 28),
                2,
                NOW,
                false
        );
        TravelPlanSummaryRow older = new TravelPlanSummaryRow(
                UUID.fromString("20000000-0000-4000-8000-000000000002"),
                "Older",
                "Busan",
                LocalDate.of(2028, 3, 1),
                1,
                NOW.minusSeconds(1),
                true
        );
        when(repository.findSummariesByOwnerId(ownerId.value(), page))
                .thenReturn(List.of(newest, older));

        var result = service.list(ownerId, 2);

        assertThat(result).extracting(plan -> plan.title()).containsExactly("Newest", "Older");
        assertThat(result).extracting(plan -> plan.dayCount()).containsExactly(2, 1);
        assertThat(result).extracting(plan -> plan.forked()).containsExactly(false, true);
        verify(repository).findSummariesByOwnerId(ownerId.value(), page);
    }

    @Test
    void rejectsAnUnboundedPlanListBeforeQuerying() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());

        assertThatThrownBy(() -> service.list(ownerId, 101))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> assertThat(((PlanningException) exception).code())
                        .isEqualTo("invalid_limit"));
        verifyNoInteractions(repository);
    }

    private static TravelPlan plan(OwnerId ownerId) {
        return TravelPlan.create(
                UUID.randomUUID(),
                ownerId.value(),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2,
                NOW.minusSeconds(1)
        );
    }

    private TravelPlanApplicationService idempotentService() {
        return new TravelPlanApplicationService(
                repository,
                placeCatalog,
                Clock.fixed(NOW, ZoneOffset.UTC),
                null,
                creationRequests,
                creationRequestLock
        );
    }
}
