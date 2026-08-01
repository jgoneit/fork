package io.github.jgoneit.fork.places.internal.domain;

import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "places")
@Access(AccessType.FIELD)
public class Place {

    private static final BigDecimal MIN_LATITUDE = new BigDecimal("-90");
    private static final BigDecimal MAX_LATITUDE = new BigDecimal("90");
    private static final BigDecimal MIN_LONGITUDE = new BigDecimal("-180");
    private static final BigDecimal MAX_LONGITUDE = new BigDecimal("180");

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 500)
    private String address;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Place() {
    }

    private Place(
            UUID id,
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.name = requiredText(name, "name", 200);
        this.address = optionalText(address, "address", 500);
        if ((latitude == null) != (longitude == null)) {
            throw new InvalidPlaceException(
                    "latitude and longitude must both be provided or both be omitted"
            );
        }
        this.latitude = normalizeCoordinate(latitude, "latitude", MIN_LATITUDE, MAX_LATITUDE);
        this.longitude = normalizeCoordinate(longitude, "longitude", MIN_LONGITUDE, MAX_LONGITUDE);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = createdAt;
    }

    public static Place register(
            PlaceId id,
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant registeredAt
    ) {
        Objects.requireNonNull(id, "id must not be null");
        return new Place(id.value(), name, address, latitude, longitude, registeredAt);
    }

    public PlaceDetails toDetails() {
        return new PlaceDetails(
                new PlaceId(id),
                name,
                address,
                latitude,
                longitude,
                lockVersion,
                createdAt,
                updatedAt
        );
    }

    private static String requiredText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new InvalidPlaceException(field + " must not be blank");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new InvalidPlaceException(field + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new InvalidPlaceException(field + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private static BigDecimal normalizeCoordinate(
            BigDecimal value,
            String field,
            BigDecimal minimum,
            BigDecimal maximum
    ) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
            throw new InvalidPlaceException(
                    field + " must be between " + minimum.toPlainString() + " and " + maximum.toPlainString()
            );
        }
        try {
            return value.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new InvalidPlaceException(field + " must not exceed 6 decimal places");
        }
    }
}
