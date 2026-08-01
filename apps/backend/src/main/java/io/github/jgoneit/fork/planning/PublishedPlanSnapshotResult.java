package io.github.jgoneit.fork.planning;

import java.time.LocalDate;
import java.util.List;

public record PublishedPlanSnapshotResult(
        String title,
        String destination,
        String zoneId,
        LocalDate startDate,
        List<TravelDayResult> days
) {

    public PublishedPlanSnapshotResult {
        days = List.copyOf(days);
    }
}
