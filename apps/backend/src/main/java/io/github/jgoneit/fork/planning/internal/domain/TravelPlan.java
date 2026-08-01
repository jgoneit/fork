package io.github.jgoneit.fork.planning.internal.domain;

import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.domain.Persistable;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "travel_plans")
public class TravelPlan implements Persistable<UUID> {

    public static final int MAX_DAY_COUNT = 365;

    /*
     * These are finite Hibernate/pgJDBC/PostgreSQL round-trip bounds, not
     * product rules about which travel years are meaningful. In particular,
     * extended ISO years such as 10000 remain valid scheduling metadata.
     */
    static final LocalDate MIN_ROUND_TRIP_START_DATE = LocalDate.of(1, 1, 1);
    static final LocalDate MAX_ROUND_TRIP_START_DATE = LocalDate.of(5_874_897, 12, 31);

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "destination", nullable = false, length = 160)
    private String destination;

    @Column(name = "zone_id", nullable = false, length = 64)
    private String zoneId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    @Column(name = "content_revision", nullable = false)
    private long contentRevision;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    @OrderBy("dayNumber ASC")
    private List<TravelDay> days = new ArrayList<>();

    protected TravelPlan() {
    }

    private TravelPlan(
            UUID id,
            UUID ownerId,
            String title,
            String destination,
            String zoneId,
            LocalDate startDate,
            int dayCount,
            Instant now
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId must not be null");
        this.title = requireText(title, "title", 160);
        this.destination = requireText(destination, "destination", 160);
        this.zoneId = validateZoneId(zoneId);
        validateDayCount(dayCount);
        this.startDate = validateStartDate(startDate, dayCount);
        this.contentRevision = 1;
        this.createdAt = Objects.requireNonNull(now, "now must not be null");
        this.updatedAt = now;
        for (int dayNumber = 1; dayNumber <= dayCount; dayNumber++) {
            days.add(new TravelDay(UUID.randomUUID(), this, dayNumber));
        }
    }

    public static TravelPlan create(
            UUID id,
            UUID ownerId,
            String title,
            String destination,
            String zoneId,
            LocalDate startDate,
            int dayCount,
            Instant now
    ) {
        return new TravelPlan(
                id,
                ownerId,
                title,
                destination,
                zoneId,
                startDate,
                dayCount,
                now
        );
    }

    public PlanItem addItem(
            int dayNumber,
            UUID itemId,
            PlaceId placeId,
            PlaceDisplaySnapshot placeSnapshot,
            LocalTime localTime,
            String note,
            Instant now
    ) {
        PlanItem item = requireDay(dayNumber).appendItem(
                itemId,
                placeId,
                placeSnapshot,
                localTime,
                note
        );
        markChanged(now);
        return item;
    }

    /**
     * Adds content while assembling a new aggregate, without recording each copied
     * item as a separate edit. This is intentionally unavailable once JPA has
     * assigned a lock version.
     */
    public PlanItem addInitialItem(
            int dayNumber,
            UUID itemId,
            PlaceId placeId,
            PlaceDisplaySnapshot placeSnapshot,
            LocalTime localTime,
            String note
    ) {
        if (lockVersion != null) {
            throw new IllegalStateException("initial items can only be added before persistence");
        }
        return requireDay(dayNumber).appendItem(
                itemId,
                placeId,
                placeSnapshot,
                localTime,
                note
        );
    }

    public boolean reorderItems(int dayNumber, List<UUID> orderedItemIds, Instant now) {
        boolean changed = requireDay(dayNumber).reorder(orderedItemIds);
        if (changed) {
            markChanged(now);
        }
        return changed;
    }

    public boolean changeStartDate(LocalDate newStartDate, Instant now) {
        LocalDate validatedStartDate = validateStartDate(newStartDate, days.size());
        if (startDate.equals(validatedStartDate)) {
            return false;
        }
        startDate = validatedStartDate;
        markChanged(now);
        return true;
    }

    public TravelDay requireDay(int dayNumber) {
        return days.stream()
                .filter(day -> day.getDayNumber() == dayNumber)
                .findFirst()
                .orElseThrow(() -> invalid(
                        "invalid_day",
                        "dayNumber must identify an existing day"
                ));
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    @Transient
    public boolean isNew() {
        return lockVersion == null;
    }

    public UUID getOwnerId() {
        return ownerId;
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

    public long getLockVersion() {
        return lockVersion == null ? 0 : lockVersion;
    }

    public long getContentRevision() {
        return contentRevision;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<TravelDay> getDays() {
        return List.copyOf(days);
    }

    public LocalDate dateFor(TravelDay day) {
        return startDate.plusDays(day.getDayNumber() - 1L);
    }

    public boolean hasAnyItem() {
        return days.stream().anyMatch(day -> !day.getItems().isEmpty());
    }

    private void markChanged(Instant now) {
        contentRevision++;
        updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw invalid("invalid_" + field, field + " must not be blank");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw invalid("invalid_" + field, field + " is too long");
        }
        return normalized;
    }

    private static String validateZoneId(String value) {
        if (value == null || value.isBlank()) {
            throw invalidRequest("invalid_zone_id", "zoneId must not be blank");
        }
        String candidate = value.trim();
        try {
            String zoneId = ZoneId.of(candidate).getId();
            if (!ZoneId.getAvailableZoneIds().contains(zoneId)) {
                throw invalidRequest(
                        "invalid_zone_id",
                        "zoneId must identify an available IANA time zone"
                );
            }
            return zoneId;
        } catch (java.time.DateTimeException exception) {
            throw invalidRequest("invalid_zone_id", "zoneId must be a valid IANA time zone");
        }
    }

    private static LocalDate validateStartDate(LocalDate value, int dayCount) {
        LocalDate startDate = Objects.requireNonNull(value, "startDate must not be null");
        if (startDate.isBefore(MIN_ROUND_TRIP_START_DATE)
                || startDate.isAfter(MAX_ROUND_TRIP_START_DATE)) {
            throw invalid(
                    "invalid_start_date",
                    "startDate must round-trip exactly as a finite persisted date"
            );
        }
        try {
            startDate.plusDays(dayCount - 1L);
        } catch (DateTimeException exception) {
            throw invalid(
                    "invalid_start_date",
                    "startDate must support every relative day in the travel plan"
            );
        }
        return startDate;
    }

    private static void validateDayCount(int dayCount) {
        if (dayCount < 1 || dayCount > MAX_DAY_COUNT) {
            throw invalid(
                    "invalid_day_count",
                    "dayCount must be between 1 and " + MAX_DAY_COUNT
            );
        }
    }

    private static PlanningException invalid(String code, String message) {
        return new PlanningException(PlanningException.Kind.UNPROCESSABLE, code, message);
    }

    private static PlanningException invalidRequest(String code, String message) {
        return new PlanningException(PlanningException.Kind.INVALID_REQUEST, code, message);
    }
}
