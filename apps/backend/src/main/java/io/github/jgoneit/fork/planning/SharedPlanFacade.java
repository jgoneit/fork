package io.github.jgoneit.fork.planning;

public interface SharedPlanFacade {

    PublishTravelPlanResult publish(PublishTravelPlanCommand command);

    PublishedPlanResult getShared(String shareToken);

    /**
     * Replays return the same target plan resource for an owner/key pair. Because the
     * target remains independently editable, a later replay returns its current
     * representation rather than a snapshot of the original HTTP response.
     */
    ForkedTravelPlanResult fork(ForkTravelPlanCommand command);
}
