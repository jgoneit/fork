package io.github.jgoneit.fork.planning;

import java.util.List;

public record ReorderPlanItemsCommand(
        OwnerId ownerId,
        TravelPlanId planId,
        long expectedVersion,
        int dayNumber,
        List<PlanItemId> orderedItemIds
) {

    public ReorderPlanItemsCommand {
        orderedItemIds = orderedItemIds == null ? null : List.copyOf(orderedItemIds);
    }
}
