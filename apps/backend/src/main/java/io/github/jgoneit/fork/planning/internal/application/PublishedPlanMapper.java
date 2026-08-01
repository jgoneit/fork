package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlaceDisplaySnapshotResult;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.PlanItemResult;
import io.github.jgoneit.fork.planning.PublicationId;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.PublishedPlanSnapshotResult;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.TravelDayResult;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.domain.PlaceDisplaySnapshot;
import io.github.jgoneit.fork.planning.internal.domain.PublishedDay;
import io.github.jgoneit.fork.planning.internal.domain.PublishedItem;
import io.github.jgoneit.fork.planning.internal.domain.PublishedPlan;

import java.util.Comparator;

final class PublishedPlanMapper {

    private PublishedPlanMapper() {
    }

    static PublishedPlanResult toResult(
            PublishedPlan publication,
            SourceAttributionResult sourceAttribution
    ) {
        return new PublishedPlanResult(
                new PublicationId(publication.getId()),
                publication.getShareToken(),
                new TravelPlanId(publication.getSourcePlanId()),
                publication.getSourceContentRevision(),
                new OwnerId(publication.getSourceOwnerId()),
                publication.getPublishedAt(),
                new PublishedPlanSnapshotResult(
                        publication.getTitle(),
                        publication.getDestination(),
                        publication.getZoneId(),
                        publication.getStartDate(),
                        publication.getDays().stream()
                                .sorted(Comparator.comparingInt(PublishedDay::getDayNumber))
                                .map(day -> toDay(publication, day))
                                .toList()
                ),
                sourceAttribution
        );
    }

    private static TravelDayResult toDay(PublishedPlan publication, PublishedDay day) {
        return new TravelDayResult(
                day.getDayNumber(),
                publication.dateFor(day),
                day.getItems().stream()
                        .sorted(Comparator.comparingInt(PublishedItem::getSortOrder))
                        .map(PublishedPlanMapper::toItem)
                        .toList()
        );
    }

    private static PlanItemResult toItem(PublishedItem item) {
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
