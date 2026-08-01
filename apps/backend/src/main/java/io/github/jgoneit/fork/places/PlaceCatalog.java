package io.github.jgoneit.fork.places;

public interface PlaceCatalog {

    PlaceDetails register(RegisterPlaceCommand command);

    PlaceDetails get(PlaceId placeId);
}
