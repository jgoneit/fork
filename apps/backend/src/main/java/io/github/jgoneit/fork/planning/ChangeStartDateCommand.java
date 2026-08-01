package io.github.jgoneit.fork.planning;

import java.time.LocalDate;

public record ChangeStartDateCommand(
        OwnerId ownerId,
        TravelPlanId planId,
        long expectedVersion,
        LocalDate startDate
) {
}
