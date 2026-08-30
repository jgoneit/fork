package io.github.jgoneit.fork.planning;

import java.util.List;

public interface TravelPlanFacade {

    TravelPlanResult create(CreateTravelPlanCommand command);

    CreateTravelPlanResult create(CreateTravelPlanCommand command, String idempotencyKey);

    TravelPlanResult get(OwnerId ownerId, TravelPlanId planId);

    List<TravelPlanSummaryResult> list(OwnerId ownerId, int limit);

    TravelPlanResult addPlanItem(AddPlanItemCommand command);

    TravelPlanResult reorderPlanItems(ReorderPlanItemsCommand command);

    TravelPlanResult changeStartDate(ChangeStartDateCommand command);
}
