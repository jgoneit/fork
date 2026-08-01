package io.github.jgoneit.fork.places.internal.persistence;

import io.github.jgoneit.fork.places.internal.domain.Place;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PlaceJpaRepository extends JpaRepository<Place, UUID> {
}
