package io.github.jgoneit.fork.planning;

import java.math.BigDecimal;

public record PlaceDisplaySnapshotResult(
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude
) {
}
