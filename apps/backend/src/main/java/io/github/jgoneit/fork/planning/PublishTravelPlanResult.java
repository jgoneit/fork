package io.github.jgoneit.fork.planning;

public record PublishTravelPlanResult(
        PublishedPlanResult publication,
        boolean created
) {
}
