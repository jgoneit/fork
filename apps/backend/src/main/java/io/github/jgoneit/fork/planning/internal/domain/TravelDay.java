package io.github.jgoneit.fork.planning.internal.domain;

import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "travel_days")
public class TravelDay {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false, updatable = false)
    private TravelPlan plan;

    @Column(name = "day_number", nullable = false, updatable = false)
    private int dayNumber;

    @OneToMany(mappedBy = "day", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC")
    private List<PlanItem> items = new ArrayList<>();

    protected TravelDay() {
    }

    TravelDay(UUID id, TravelPlan plan, int dayNumber) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.plan = Objects.requireNonNull(plan, "plan must not be null");
        if (dayNumber < 1) {
            throw invalid("invalid_day", "dayNumber must be positive");
        }
        this.dayNumber = dayNumber;
    }

    PlanItem appendItem(
            UUID itemId,
            PlaceId placeId,
            PlaceDisplaySnapshot placeSnapshot,
            LocalTime localTime,
            String note
    ) {
        PlanItem item = new PlanItem(
                itemId,
                this,
                items.size(),
                placeId,
                placeSnapshot,
                localTime,
                note
        );
        items.add(item);
        return item;
    }

    boolean reorder(List<UUID> orderedItemIds) {
        if (orderedItemIds == null) {
            throw invalid("invalid_item_order", "itemIds must not be null");
        }
        Set<UUID> submitted = new HashSet<>(orderedItemIds);
        Set<UUID> current = new HashSet<>();
        for (PlanItem item : items) {
            current.add(item.getId());
        }
        if (orderedItemIds.size() != items.size()
                || submitted.size() != orderedItemIds.size()
                || !submitted.equals(current)) {
            throw invalid(
                    "invalid_item_order",
                    "itemIds must contain every item in the day exactly once"
            );
        }

        boolean changed = false;
        for (int index = 0; index < orderedItemIds.size(); index++) {
            UUID requestedId = orderedItemIds.get(index);
            PlanItem item = findItem(requestedId);
            changed |= item.getSortOrder() != index;
            item.moveTo(index);
        }
        items.sort(java.util.Comparator.comparingInt(PlanItem::getSortOrder));
        return changed;
    }

    public UUID getId() {
        return id;
    }

    public int getDayNumber() {
        return dayNumber;
    }

    public List<PlanItem> getItems() {
        return List.copyOf(items);
    }

    private PlanItem findItem(UUID itemId) {
        return items.stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> invalid(
                        "invalid_item_order",
                        "itemIds must contain every item in the day exactly once"
                ));
    }

    private static PlanningException invalid(String code, String message) {
        return new PlanningException(PlanningException.Kind.UNPROCESSABLE, code, message);
    }
}
