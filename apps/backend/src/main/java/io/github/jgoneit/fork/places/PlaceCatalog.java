package io.github.jgoneit.fork.places;

import java.util.List;

public interface PlaceCatalog {

    PlaceDetails register(RegisterPlaceCommand command);

    RegisterPlaceResult register(RegisterPlaceCommand command, String idempotencyKey);

    List<PlaceDetails> list(int limit);

    PlaceDetails get(PlaceId placeId);
}
