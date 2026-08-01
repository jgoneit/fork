package io.github.jgoneit.fork.planning;

import java.time.LocalDate;
import java.util.List;

public record TravelPlanResult(
        TravelPlanId planId,
        String title,
        String destination,
        String zoneId,
        LocalDate startDate,
        long version,
        long contentRevision,
        List<TravelDayResult> days,
        SourceAttributionResult sourceAttribution
) {

    public TravelPlanResult {
        days = List.copyOf(days);
    }

    public TravelPlanResult(
            TravelPlanId planId,
            String title,
            String destination,
            String zoneId,
            LocalDate startDate,
            long version,
            long contentRevision,
            List<TravelDayResult> days
    ) {
        this(
                planId,
                title,
                destination,
                zoneId,
                startDate,
                version,
                contentRevision,
                days,
                null
        );
    }
}
