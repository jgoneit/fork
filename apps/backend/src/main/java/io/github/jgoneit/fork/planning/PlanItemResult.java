package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceId;

import java.time.LocalTime;

public record PlanItemResult(
        PlanItemId itemId,
        int sortOrder,
        PlaceId placeId,
        PlaceDisplaySnapshotResult placeSnapshot,
        LocalTime localTime,
        String note
) {
}
