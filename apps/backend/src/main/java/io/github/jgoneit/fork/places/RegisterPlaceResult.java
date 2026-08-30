package io.github.jgoneit.fork.places;

public record RegisterPlaceResult(
        PlaceDetails place,
        boolean created
) {
}
