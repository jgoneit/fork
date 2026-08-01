package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TravelPlanApplicationServiceTest {

    private static final Instant NOW = Instant.parse("2028-02-01T00:00:00Z");

    @Mock
    private TravelPlanRepository repository;

    @Mock
    private PlaceCatalog placeCatalog;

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
}
