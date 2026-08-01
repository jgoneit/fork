package io.github.jgoneit.fork.places.internal.web;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/places")
public class PlaceController {

    private final PlaceCatalog places;

    public PlaceController(PlaceCatalog places) {
        this.places = places;
    }

    @PostMapping
    public ResponseEntity<PlaceResponse> register(@Valid @RequestBody RegisterPlaceRequest request) {
        PlaceDetails registered = places.register(request.toCommand());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{placeId}")
                .buildAndExpand(registered.id().value())
                .toUri();
        return ResponseEntity.created(location).body(PlaceResponse.from(registered));
    }

    @GetMapping("/{placeId}")
    public PlaceResponse get(@PathVariable UUID placeId) {
        return PlaceResponse.from(places.get(new PlaceId(placeId)));
    }

    public record RegisterPlaceRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 500) String address,
            @Digits(integer = 2, fraction = 6)
            @DecimalMin(value = "-90.0")
            @DecimalMax(value = "90.0")
            BigDecimal latitude,
            @Digits(integer = 3, fraction = 6)
            @DecimalMin(value = "-180.0")
            @DecimalMax(value = "180.0")
            BigDecimal longitude
    ) {

        RegisterPlaceCommand toCommand() {
            return new RegisterPlaceCommand(name, address, latitude, longitude);
        }
    }

    public record PlaceResponse(
            UUID placeId,
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {

        static PlaceResponse from(PlaceDetails details) {
            return new PlaceResponse(
                    details.id().value(),
                    details.name(),
                    details.address(),
                    details.latitude(),
                    details.longitude(),
                    details.version(),
                    details.createdAt(),
                    details.updatedAt()
            );
        }
    }
}
