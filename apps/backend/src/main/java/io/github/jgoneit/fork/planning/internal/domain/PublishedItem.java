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
import org.hibernate.annotations.Immutable;

import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "publication_items")
public class PublishedItem {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publication_day_id", nullable = false, updatable = false)
    private PublishedDay day;

    @Column(name = "sort_order", nullable = false, updatable = false)
    private int sortOrder;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Embedded
    private PlaceDisplaySnapshot placeSnapshot;

    @Column(name = "local_time", updatable = false)
    private LocalTime localTime;

    @Column(name = "note", updatable = false, length = 2_000)
    private String note;

    protected PublishedItem() {
    }

    private PublishedItem(
            UUID id,
            PublishedDay day,
            int sortOrder,
            PlaceId placeId,
            PlaceDisplaySnapshot placeSnapshot,
            LocalTime localTime,
            String note
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.day = Objects.requireNonNull(day, "day must not be null");
        if (sortOrder < 0) {
            throw new IllegalArgumentException("sortOrder must not be negative");
        }
        this.sortOrder = sortOrder;
        this.placeId = Objects.requireNonNull(placeId, "placeId must not be null").value();
        this.placeSnapshot = Objects.requireNonNull(
                placeSnapshot,
                "placeSnapshot must not be null"
        );
        this.localTime = localTime;
        this.note = note;
    }

    static PublishedItem snapshot(UUID id, PublishedDay day, PlanItem source) {
        PlaceDisplaySnapshot sourcePlace = source.getPlaceSnapshot();
        return new PublishedItem(
                id,
                day,
                source.getSortOrder(),
                source.getPlaceId(),
                PlaceDisplaySnapshot.of(
                        sourcePlace.getName(),
                        sourcePlace.getAddress(),
                        sourcePlace.getLatitude(),
                        sourcePlace.getLongitude()
                ),
                source.getLocalTime(),
                source.getNote()
        );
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
}
