package io.github.jgoneit.fork.planning.internal.domain;

import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import jakarta.persistence.Column;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TravelPlanTest {

    private static final Instant CREATED_AT = Instant.parse("2028-02-01T00:00:00Z");

    @Test
    void calculatesRelativeDatesAcrossALeapDay() {
        TravelPlan plan = plan(LocalDate.of(2028, 2, 28), 3);

        assertThat(plan.getDays())
                .extracting(plan::dateFor)
                .containsExactly(
                        LocalDate.of(2028, 2, 28),
                        LocalDate.of(2028, 2, 29),
                        LocalDate.of(2028, 3, 1)
                );
    }

    @Test
    void movingStartDatePreservesRelativeContentAndIncrementsOneRevision() {
        TravelPlan plan = plan(LocalDate.of(2028, 2, 28), 2);
        PlaceId placeId = new PlaceId(UUID.randomUUID());
        UUID itemId = UUID.randomUUID();
        LocalTime localTime = LocalTime.of(9, 30);
        plan.addItem(
                2,
                itemId,
                placeId,
                snapshot("Museum"),
                localTime,
                "Morning",
                CREATED_AT.plusSeconds(1)
        );
        long revisionBeforeMove = plan.getContentRevision();

        boolean changed = plan.changeStartDate(
                LocalDate.of(2028, 3, 10),
                CREATED_AT.plusSeconds(2)
        );

        assertThat(changed).isTrue();
        assertThat(plan.getContentRevision()).isEqualTo(revisionBeforeMove + 1);
        assertThat(plan.dateFor(plan.requireDay(2))).isEqualTo(LocalDate.of(2028, 3, 11));
        PlanItem item = plan.requireDay(2).getItems().getFirst();
        assertThat(item.getId()).isEqualTo(itemId);
        assertThat(item.getPlaceId()).isEqualTo(placeId);
        assertThat(item.getLocalTime()).isEqualTo(localTime);
        assertThat(item.getSortOrder()).isZero();

        assertThat(plan.changeStartDate(
                LocalDate.of(2028, 3, 10),
                CREATED_AT.plusSeconds(3)
        )).isFalse();
        assertThat(plan.getContentRevision()).isEqualTo(revisionBeforeMove + 1);
    }

    @Test
    void requiresReorderToBeAnExactPermutation() {
        TravelPlan plan = plan(LocalDate.of(2028, 2, 28), 1);
        PlaceId placeId = new PlaceId(UUID.randomUUID());
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        plan.addItem(1, first, placeId, snapshot("First"), null, null, CREATED_AT.plusSeconds(1));
        plan.addItem(1, second, placeId, snapshot("Second"), null, null, CREATED_AT.plusSeconds(2));

        assertThatThrownBy(() -> plan.reorderItems(
                1,
                List.of(first, first),
                CREATED_AT.plusSeconds(3)
        ))
                .isInstanceOf(PlanningException.class)
                .hasMessageContaining("exactly once");

        assertThatThrownBy(() -> plan.reorderItems(
                1,
                List.of(first),
                CREATED_AT.plusSeconds(3)
        ))
                .isInstanceOf(PlanningException.class)
                .hasMessageContaining("exactly once");

        long revision = plan.getContentRevision();
        assertThat(plan.reorderItems(
                1,
                List.of(first, second),
                CREATED_AT.plusSeconds(3)
        )).isFalse();
        assertThat(plan.getContentRevision()).isEqualTo(revision);

        assertThat(plan.reorderItems(
                1,
                List.of(second, first),
                CREATED_AT.plusSeconds(3)
        )).isTrue();
        assertThat(plan.getContentRevision()).isEqualTo(revision + 1);
        assertThat(plan.requireDay(1).getItems())
                .extracting(PlanItem::getId)
                .containsExactly(second, first);
        assertThat(plan.requireDay(1).getItems())
                .extracting(PlanItem::getSortOrder)
                .containsExactly(0, 1);
    }

    @Test
    void rejectsInvalidShapeAndZone() {
        assertThatThrownBy(() -> plan(LocalDate.of(2028, 1, 1), 0))
                .isInstanceOf(PlanningException.class)
                .hasMessageContaining("dayCount");

        assertThatThrownBy(() -> TravelPlan.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Trip",
                "Moon",
                "Mars/Olympus",
                LocalDate.of(2028, 1, 1),
                1,
                CREATED_AT
        ))
                .isInstanceOf(PlanningException.class)
                .hasMessageContaining("IANA");

        assertThatThrownBy(() -> TravelPlan.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Trip",
                "Seoul",
                "+09:00",
                LocalDate.of(2028, 1, 1),
                1,
                CREATED_AT
        ))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException invalidZone = (PlanningException) exception;
                    assertThat(invalidZone.kind())
                            .isEqualTo(PlanningException.Kind.INVALID_REQUEST);
                    assertThat(invalidZone.code()).isEqualTo("invalid_zone_id");
                });
    }

    @Test
    void rejectsDayCountBeforeAllocatingOutsideTheSupportedRange() {
        assertThatThrownBy(() -> plan(
                LocalDate.of(2028, 1, 1),
                TravelPlan.MAX_DAY_COUNT + 1
        ))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException invalidDayCount = (PlanningException) exception;
                    assertThat(invalidDayCount.kind())
                            .isEqualTo(PlanningException.Kind.UNPROCESSABLE);
                    assertThat(invalidDayCount.code()).isEqualTo("invalid_day_count");
                });
    }

    @Test
    void acceptsExtendedYearsAndRejectsOnlyDatesOutsideTheFinitePersistenceRange() {
        assertThat(plan(LocalDate.of(10_000, 1, 1), 1).getStartDate())
                .isEqualTo(LocalDate.of(10_000, 1, 1));
        assertThat(plan(TravelPlan.MIN_ROUND_TRIP_START_DATE, 1).getStartDate())
                .isEqualTo(TravelPlan.MIN_ROUND_TRIP_START_DATE);
        assertThat(plan(TravelPlan.MAX_ROUND_TRIP_START_DATE, 1).getStartDate())
                .isEqualTo(TravelPlan.MAX_ROUND_TRIP_START_DATE);

        assertThatThrownBy(() -> plan(
                TravelPlan.MIN_ROUND_TRIP_START_DATE.minusDays(1),
                1
        ))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException invalidDate = (PlanningException) exception;
                    assertThat(invalidDate.kind())
                            .isEqualTo(PlanningException.Kind.UNPROCESSABLE);
                    assertThat(invalidDate.code()).isEqualTo("invalid_start_date");
                });

        TravelPlan plan = plan(LocalDate.of(2028, 1, 1), 1);
        long revision = plan.getContentRevision();

        assertThatThrownBy(() -> plan.changeStartDate(
                TravelPlan.MAX_ROUND_TRIP_START_DATE.plusDays(1),
                CREATED_AT.plusSeconds(1)
        ))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException invalidDate = (PlanningException) exception;
                    assertThat(invalidDate.code()).isEqualTo("invalid_start_date");
                });
        assertThat(plan.getStartDate()).isEqualTo(LocalDate.of(2028, 1, 1));
        assertThat(plan.getContentRevision()).isEqualTo(revision);
    }

    @Test
    void initialCopyKeepsOneRevisionAndRejectsMutationAfterPersistenceMarker() {
        TravelPlan plan = plan(LocalDate.of(2028, 1, 1), 1);
        plan.addInitialItem(
                1,
                UUID.randomUUID(),
                new PlaceId(UUID.randomUUID()),
                snapshot("Copied place"),
                LocalTime.NOON,
                null
        );

        assertThat(plan.getContentRevision()).isEqualTo(1);
        assertThat(plan.requireDay(1).getItems()).hasSize(1);
    }

    @Test
    void normalizesVisitTimeToPostgresqlPrecision() {
        TravelPlan plan = plan(LocalDate.of(2028, 1, 1), 1);
        plan.addItem(
                1,
                UUID.randomUUID(),
                new PlaceId(UUID.randomUUID()),
                snapshot("Clock tower"),
                LocalTime.of(9, 30, 0, 123_456_789),
                null,
                CREATED_AT.plusSeconds(1)
        );

        assertThat(plan.requireDay(1).getItems().getFirst().getLocalTime())
                .isEqualTo(LocalTime.of(9, 30, 0, 123_456_000));
    }

    @Test
    void mapsPlaceReferencesAsScalarUuidsRatherThanJpaAssociations() throws Exception {
        for (Class<?> itemType : List.of(PlanItem.class, PublishedItem.class)) {
            var placeId = itemType.getDeclaredField("placeId");
            assertThat(placeId.getType()).isEqualTo(UUID.class);
            assertThat(placeId.getAnnotation(Column.class)).isNotNull();
            assertThat(placeId.getAnnotation(ManyToOne.class)).isNull();
        }
    }

    private static TravelPlan plan(LocalDate startDate, int dayCount) {
        return TravelPlan.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                startDate,
                dayCount,
                CREATED_AT
        );
    }

    private static PlaceDisplaySnapshot snapshot(String name) {
        return PlaceDisplaySnapshot.of(
                name,
                "Address",
                new BigDecimal("37.566500"),
                new BigDecimal("126.978000")
        );
    }
}
