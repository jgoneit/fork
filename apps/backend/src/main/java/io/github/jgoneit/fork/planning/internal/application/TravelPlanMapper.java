package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.planning.PlaceDisplaySnapshotResult;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.PlanItemResult;
import io.github.jgoneit.fork.planning.TravelDayResult;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.internal.domain.PlaceDisplaySnapshot;
import io.github.jgoneit.fork.planning.internal.domain.PlanItem;
import io.github.jgoneit.fork.planning.internal.domain.TravelDay;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;

import java.util.Comparator;

final class TravelPlanMapper {

    private TravelPlanMapper() {
    }

    static TravelPlanResult toResult(TravelPlan plan) {
        return toResult(plan, null);
    }

    static TravelPlanResult toResult(
            TravelPlan plan,
            io.github.jgoneit.fork.planning.SourceAttributionResult sourceAttribution
    ) {
        return new TravelPlanResult(
                new TravelPlanId(plan.getId()),
                plan.getTitle(),
                plan.getDestination(),
                plan.getZoneId(),
                plan.getStartDate(),
                plan.getLockVersion(),
                plan.getContentRevision(),
                plan.getDays().stream()
                        .sorted(Comparator.comparingInt(TravelDay::getDayNumber))
                        .map(day -> toDayResult(plan, day))
                        .toList(),
                sourceAttribution
        );
    }

    private static TravelDayResult toDayResult(TravelPlan plan, TravelDay day) {
        return new TravelDayResult(
                day.getDayNumber(),
                plan.dateFor(day),
                day.getItems().stream()
                        .sorted(Comparator.comparingInt(PlanItem::getSortOrder))
                        .map(TravelPlanMapper::toItemResult)
                        .toList()
        );
    }

    private static PlanItemResult toItemResult(PlanItem item) {
        PlaceDisplaySnapshot snapshot = item.getPlaceSnapshot();
        return new PlanItemResult(
                new PlanItemId(item.getId()),
                item.getSortOrder(),
                item.getPlaceId(),
                new PlaceDisplaySnapshotResult(
                        snapshot.getName(),
                        snapshot.getAddress(),
                        snapshot.getLatitude(),
                        snapshot.getLongitude()
                ),
                item.getLocalTime(),
                item.getNote()
        );
    }
}
