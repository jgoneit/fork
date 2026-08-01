package io.github.jgoneit.fork.planning.internal.domain;

import io.github.jgoneit.fork.places.PlaceId;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "plan_items")
public class PlanItem {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "day_id", nullable = false, updatable = false)
    private TravelDay day;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Embedded
    private PlaceDisplaySnapshot placeSnapshot;

    @Column(name = "local_time")
    private LocalTime localTime;

    @Column(name = "note", length = 2_000)
    private String note;

    protected PlanItem() {
    }

    PlanItem(
            UUID id,
            TravelDay day,
            int sortOrder,
            PlaceId placeId,
            PlaceDisplaySnapshot placeSnapshot,
            LocalTime localTime,
            String note
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.day = Objects.requireNonNull(day, "day must not be null");
        if (sortOrder < 0) {
            throw invalid("invalid_sort_order", "sortOrder must not be negative");
        }
        this.sortOrder = sortOrder;
        this.placeId = Objects.requireNonNull(placeId, "placeId must not be null").value();
        this.placeSnapshot = Objects.requireNonNull(placeSnapshot, "placeSnapshot must not be null");
        this.localTime = localTime == null ? null : localTime.truncatedTo(ChronoUnit.MICROS);
        this.note = normalizeNote(note);
    }

    public UUID getId() {
        return id;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public PlaceId getPlaceId() {
        return new PlaceId(placeId);
    }

    public PlaceDisplaySnapshot getPlaceSnapshot() {
        return placeSnapshot;
    }

    public LocalTime getLocalTime() {
        return localTime;
    }

    public String getNote() {
        return note;
    }

    void moveTo(int newSortOrder) {
        if (newSortOrder < 0) {
            throw invalid("invalid_sort_order", "sortOrder must not be negative");
        }
        this.sortOrder = newSortOrder;
    }

    private static String normalizeNote(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > 2_000) {
            throw invalid("invalid_note", "note must be at most 2000 characters");
        }
        return normalized;
    }

    private static io.github.jgoneit.fork.planning.internal.PlanningException invalid(
            String code,
            String message
    ) {
        return new io.github.jgoneit.fork.planning.internal.PlanningException(
                io.github.jgoneit.fork.planning.internal.PlanningException.Kind.UNPROCESSABLE,
                code,
                message
        );
    }
}
