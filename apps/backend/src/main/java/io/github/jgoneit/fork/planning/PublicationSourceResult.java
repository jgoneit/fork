package io.github.jgoneit.fork.planning;

public record PublicationSourceResult(
        TravelPlanId planId,
        PublicationId publicationId,
        long contentRevision,
        OwnerId ownerId
) {
}
