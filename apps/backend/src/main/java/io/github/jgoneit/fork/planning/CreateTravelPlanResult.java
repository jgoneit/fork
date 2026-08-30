package io.github.jgoneit.fork.planning;

public record CreateTravelPlanResult(
        TravelPlanResult plan,
        boolean created
) {
}
