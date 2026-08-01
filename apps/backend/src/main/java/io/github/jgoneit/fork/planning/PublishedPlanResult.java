package io.github.jgoneit.fork.planning;

import java.time.Instant;

public record PublishedPlanResult(
        PublicationId publicationId,
        String shareToken,
        TravelPlanId sourcePlanId,
        long sourceContentRevision,
        OwnerId publisherOwnerId,
        Instant publishedAt,
        PublishedPlanSnapshotResult plan,
        SourceAttributionResult sourceAttribution
) {
}
