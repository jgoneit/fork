package io.github.jgoneit.fork.planning;

import java.time.LocalDate;

public record CreateTravelPlanCommand(
        OwnerId ownerId,
        String title,
        String destination,
        String zoneId,
        LocalDate startDate,
        int dayCount
) {
}
