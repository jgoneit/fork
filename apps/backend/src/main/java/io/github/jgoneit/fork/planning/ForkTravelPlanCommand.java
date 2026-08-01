package io.github.jgoneit.fork.planning;

import java.time.LocalDate;

public record ForkTravelPlanCommand(
        OwnerId ownerId,
        String shareToken,
        LocalDate startDate,
        String idempotencyKey
) {
}
