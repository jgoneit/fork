package io.github.jgoneit.fork.planning;

public interface TravelPlanFacade {

    TravelPlanResult create(CreateTravelPlanCommand command);

    TravelPlanResult get(OwnerId ownerId, TravelPlanId planId);

    TravelPlanResult addPlanItem(AddPlanItemCommand command);

    TravelPlanResult reorderPlanItems(ReorderPlanItemsCommand command);

    TravelPlanResult changeStartDate(ChangeStartDateCommand command);
}
