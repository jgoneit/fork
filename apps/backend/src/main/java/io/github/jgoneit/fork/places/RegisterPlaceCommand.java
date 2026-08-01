package io.github.jgoneit.fork.places;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record RegisterPlaceCommand(
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude
) {

    private static final BigDecimal MIN_LATITUDE = new BigDecimal("-90");
    private static final BigDecimal MAX_LATITUDE = new BigDecimal("90");
    private static final BigDecimal MIN_LONGITUDE = new BigDecimal("-180");
    private static final BigDecimal MAX_LONGITUDE = new BigDecimal("180");

    public RegisterPlaceCommand {
        name = requiredText(name, "name", 200);
        address = optionalText(address, "address", 500);
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException(
                    "latitude and longitude must both be provided or both be omitted"
            );
        }
        latitude = normalizeCoordinate(latitude, "latitude", MIN_LATITUDE, MAX_LATITUDE);
        longitude = normalizeCoordinate(longitude, "longitude", MIN_LONGITUDE, MAX_LONGITUDE);
    }

    private static String requiredText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " must not exceed " + maxLength + " characters");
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
            throw new IllegalArgumentException(
                    field + " must be between " + minimum.toPlainString() + " and " + maximum.toPlainString()
            );
        }
        try {
            return value.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(field + " must not exceed 6 decimal places", exception);
        }
    }
}
