package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublicationId;
import io.github.jgoneit.fork.planning.PublicationSourceResult;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.domain.PlanLineage;
import io.github.jgoneit.fork.planning.internal.domain.PublishedPlan;
import io.github.jgoneit.fork.planning.internal.persistence.PlanLineageRepository;
import io.github.jgoneit.fork.planning.internal.persistence.PublishedPlanRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class LineageAttributionService {

    private final PlanLineageRepository lineageRepository;
    private final PublishedPlanRepository publicationRepository;

    public LineageAttributionService(
            PlanLineageRepository lineageRepository,
            PublishedPlanRepository publicationRepository
    ) {
        this.lineageRepository = lineageRepository;
        this.publicationRepository = publicationRepository;
    }

    public SourceAttributionResult forPlan(UUID planId) {
        return lineageRepository.findById(planId)
                .map(this::forLineage)
                .orElse(null);
    }

    public SourceAttributionResult forPublication(PublishedPlan publication) {
        UUID immediateId = publication.getImmediateSourcePublicationId();
        if (immediateId == null) {
            return null;
        }
        return references(immediateId, publication.getRootSourcePublicationId());
    }

    public SourceAttributionResult forForkFrom(PublishedPlan publication) {
        UUID rootId = publication.getRootSourcePublicationId() == null
                ? publication.getId()
                : publication.getRootSourcePublicationId();
        PublishedPlan root = rootId.equals(publication.getId())
                ? publication
                : requirePublication(rootId);
        return new SourceAttributionResult(reference(publication), reference(root));
    }

    private SourceAttributionResult forLineage(PlanLineage lineage) {
        return references(
                lineage.getSourcePublicationId(),
                lineage.getRootPublicationId()
        );
    }

    private SourceAttributionResult references(UUID immediateId, UUID rootId) {
        PublishedPlan immediate = requirePublication(immediateId);
        PublishedPlan root = rootId.equals(immediateId)
                ? immediate
                : requirePublication(rootId);
        return new SourceAttributionResult(reference(immediate), reference(root));
    }

    private PublishedPlan requirePublication(UUID publicationId) {
        return publicationRepository.findById(publicationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Persisted lineage refers to a missing publication"
                ));
    }

    private static PublicationSourceResult reference(PublishedPlan publication) {
        return new PublicationSourceResult(
                new TravelPlanId(publication.getSourcePlanId()),
                new PublicationId(publication.getId()),
                publication.getSourceContentRevision(),
                new OwnerId(publication.getSourceOwnerId())
        );
    }
}
