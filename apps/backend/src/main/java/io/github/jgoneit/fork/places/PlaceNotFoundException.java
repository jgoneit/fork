package io.github.jgoneit.fork.places;

public final class PlaceNotFoundException extends RuntimeException {

    public PlaceNotFoundException(PlaceId placeId) {
        super("Place not found: " + placeId);
    }
}
