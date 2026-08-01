package io.github.jgoneit.fork.planning;

public record PublishTravelPlanCommand(
        OwnerId ownerId,
        TravelPlanId planId,
        long expectedVersion
) {
}
