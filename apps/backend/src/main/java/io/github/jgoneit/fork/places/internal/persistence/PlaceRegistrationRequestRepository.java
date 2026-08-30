package io.github.jgoneit.fork.places.internal.persistence;

import io.github.jgoneit.fork.places.internal.domain.PlaceRegistrationRequest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlaceRegistrationRequestRepository
        extends JpaRepository<PlaceRegistrationRequest, String> {
}
