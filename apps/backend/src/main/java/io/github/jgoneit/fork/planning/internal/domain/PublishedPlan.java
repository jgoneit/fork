package io.github.jgoneit.fork.planning.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "plan_publications")
public class PublishedPlan implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "source_plan_id", nullable = false, updatable = false)
    private UUID sourcePlanId;

    @Column(name = "source_owner_id", nullable = false, updatable = false)
    private UUID sourceOwnerId;

    @Column(name = "source_content_revision", nullable = false, updatable = false)
    private long sourceContentRevision;

    @Column(name = "share_token", nullable = false, updatable = false, length = 64)
    private String shareToken;

    @Column(name = "published_at", nullable = false, updatable = false)
    private Instant publishedAt;

    @Column(name = "title", nullable = false, updatable = false, length = 160)
    private String title;

    @Column(name = "destination", nullable = false, updatable = false, length = 160)
    private String destination;

    @Column(name = "zone_id", nullable = false, updatable = false, length = 64)
    private String zoneId;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "immediate_source_publication_id", updatable = false)
    private UUID immediateSourcePublicationId;

    @Column(name = "root_source_publication_id", updatable = false)
    private UUID rootSourcePublicationId;

    @OneToMany(mappedBy = "publication", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    @OrderBy("dayNumber ASC")
    private List<PublishedDay> days = new ArrayList<>();

    @Transient
    private boolean newEntity = true;

    protected PublishedPlan() {
    }

    private PublishedPlan(
            UUID id,
            TravelPlan source,
            String shareToken,
            Instant publishedAt,
            UUID immediateSourcePublicationId,
            UUID rootSourcePublicationId
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.sourcePlanId = source.getId();
        this.sourceOwnerId = source.getOwnerId();
        this.sourceContentRevision = source.getContentRevision();
        this.shareToken = requireToken(shareToken);
        this.publishedAt = Objects.requireNonNull(publishedAt, "publishedAt must not be null");
        this.title = source.getTitle();
        this.destination = source.getDestination();
        this.zoneId = source.getZoneId();
        this.startDate = source.getStartDate();
        if ((immediateSourcePublicationId == null) != (rootSourcePublicationId == null)) {
            throw new IllegalArgumentException(
                    "immediate and root source publication ids must both be present or absent"
            );
        }
        this.immediateSourcePublicationId = immediateSourcePublicationId;
        this.rootSourcePublicationId = rootSourcePublicationId;

        source.getDays().stream()
                .sorted(Comparator.comparingInt(TravelDay::getDayNumber))
                .forEach(day -> days.add(PublishedDay.snapshot(UUID.randomUUID(), this, day)));
    }

    public static PublishedPlan snapshot(
            UUID id,
            TravelPlan source,
            String shareToken,
            Instant publishedAt,
            UUID immediateSourcePublicationId,
            UUID rootSourcePublicationId
    ) {
        return new PublishedPlan(
                id,
                Objects.requireNonNull(source, "source must not be null"),
                shareToken,
                publishedAt,
                immediateSourcePublicationId,
                rootSourcePublicationId
        );
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        newEntity = false;
    }

    public UUID getSourcePlanId() {
        return sourcePlanId;
    }

    public UUID getSourceOwnerId() {
        return sourceOwnerId;
    }

    public long getSourceContentRevision() {
        return sourceContentRevision;
    }

    public String getShareToken() {
        return shareToken;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getTitle() {
        return title;
    }

    public String getDestination() {
        return destination;
    }

    public String getZoneId() {
        return zoneId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public UUID getImmediateSourcePublicationId() {
        return immediateSourcePublicationId;
    }

    public UUID getRootSourcePublicationId() {
        return rootSourcePublicationId;
    }

    public List<PublishedDay> getDays() {
        return List.copyOf(days);
    }

    public LocalDate dateFor(PublishedDay day) {
        return startDate.plusDays(day.getDayNumber() - 1L);
    }

    private static String requireToken(String value) {
        if (value == null || value.isBlank() || value.length() > 64) {
            throw new IllegalArgumentException("share token must contain at most 64 characters");
        }
        return value;
    }
}
