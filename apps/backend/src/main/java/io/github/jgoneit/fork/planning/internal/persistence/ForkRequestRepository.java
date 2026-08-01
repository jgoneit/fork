package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.ForkRequest;
import io.github.jgoneit.fork.planning.internal.domain.ForkRequestId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ForkRequestRepository extends JpaRepository<ForkRequest, ForkRequestId> {
}
