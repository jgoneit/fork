package io.github.jgoneit.fork.places.internal.persistence;

import io.github.jgoneit.fork.places.internal.domain.Place;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PlaceJpaRepository extends JpaRepository<Place, UUID> {

    List<Place> findAllBy(Pageable pageable);
}
