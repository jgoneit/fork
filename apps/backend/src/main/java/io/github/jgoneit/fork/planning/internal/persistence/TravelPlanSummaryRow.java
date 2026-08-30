package io.github.jgoneit.fork.planning.internal.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TravelPlanSummaryRow(
        UUID planId,
        String title,
        String destination,
        LocalDate startDate,
        int dayCount,
        Instant updatedAt,
        boolean forked
) {
}
