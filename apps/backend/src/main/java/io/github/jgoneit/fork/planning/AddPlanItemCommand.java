package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceId;

import java.time.LocalTime;

public record AddPlanItemCommand(
        OwnerId ownerId,
        TravelPlanId planId,
        long expectedVersion,
        int dayNumber,
        PlaceId placeId,
        LocalTime localTime,
        String note
) {
}
