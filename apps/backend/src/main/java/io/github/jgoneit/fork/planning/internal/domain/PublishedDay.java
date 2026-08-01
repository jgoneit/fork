package io.github.jgoneit.fork.planning.internal.domain;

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
import org.hibernate.annotations.Immutable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "publication_days")
public class PublishedDay {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publication_id", nullable = false, updatable = false)
    private PublishedPlan publication;

    @Column(name = "day_number", nullable = false, updatable = false)
    private int dayNumber;

    @OneToMany(mappedBy = "day", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC")
    private List<PublishedItem> items = new ArrayList<>();

    protected PublishedDay() {
    }

    private PublishedDay(UUID id, PublishedPlan publication, int dayNumber) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.publication = Objects.requireNonNull(publication, "publication must not be null");
        if (dayNumber < 1) {
            throw new IllegalArgumentException("dayNumber must be positive");
        }
        this.dayNumber = dayNumber;
    }

    static PublishedDay snapshot(UUID id, PublishedPlan publication, TravelDay source) {
        PublishedDay snapshot = new PublishedDay(id, publication, source.getDayNumber());
        source.getItems().stream()
                .sorted(Comparator.comparingInt(PlanItem::getSortOrder))
                .forEach(item -> snapshot.items.add(PublishedItem.snapshot(
                        UUID.randomUUID(),
                        snapshot,
                        item
                )));
        return snapshot;
    }

    public UUID getId() {
        return id;
    }

    public int getDayNumber() {
        return dayNumber;
    }

    public List<PublishedItem> getItems() {
        return List.copyOf(items);
    }
}
