package io.github.jgoneit.fork.planning.internal.domain;

import io.github.jgoneit.fork.places.PlaceDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.util.Objects;

@Embeddable
public class PlaceDisplaySnapshot {

    @Column(name = "place_name", nullable = false, length = 200)
    private String name;

    @Column(name = "place_address", length = 500)
    private String address;

    @Column(name = "place_latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "place_longitude", precision = 10, scale = 6)
    private BigDecimal longitude;

    protected PlaceDisplaySnapshot() {
    }

    private PlaceDisplaySnapshot(
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude
    ) {
        this.name = requireText(name, "place name", 200);
        this.address = optionalText(address, 500);
        if ((latitude == null) != (longitude == null)) {
            throw invalid("coordinates", "latitude and longitude must be supplied together");
        }
        if (latitude != null
                && (latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0)) {
            throw invalid("coordinates", "latitude must be between -90 and 90");
        }
        if (longitude != null
                && (longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0)) {
            throw invalid("coordinates", "longitude must be between -180 and 180");
        }
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public static PlaceDisplaySnapshot from(PlaceDetails place) {
        Objects.requireNonNull(place, "place must not be null");
        return new PlaceDisplaySnapshot(
                place.name(),
                place.address(),
                place.latitude(),
                place.longitude()
        );
    }

    public static PlaceDisplaySnapshot of(
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude
    ) {
        return new PlaceDisplaySnapshot(name, address, latitude, longitude);
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw invalid("invalid_place_snapshot", field + " must not be blank");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw invalid("invalid_place_snapshot", field + " is too long");
        }
        return normalized;
    }

    private static String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw invalid("invalid_place_snapshot", "place address is too long");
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
