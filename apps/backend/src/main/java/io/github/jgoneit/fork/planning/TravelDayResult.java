package io.github.jgoneit.fork.planning;

import java.time.LocalDate;
import java.util.List;

public record TravelDayResult(
        int dayNumber,
        LocalDate date,
        List<PlanItemResult> items
) {

    public TravelDayResult {
        items = List.copyOf(items);
    }
}
