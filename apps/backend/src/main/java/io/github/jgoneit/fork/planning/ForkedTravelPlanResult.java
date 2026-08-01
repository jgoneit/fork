package io.github.jgoneit.fork.planning;

public record ForkedTravelPlanResult(
        TravelPlanResult plan,
        boolean replayed
) {
}
