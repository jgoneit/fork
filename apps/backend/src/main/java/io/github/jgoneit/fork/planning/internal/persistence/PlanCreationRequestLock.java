package io.github.jgoneit.fork.planning.internal.persistence;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
public class PlanCreationRequestLock {

    private final EntityManager entityManager;

    public PlanCreationRequestLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public void acquire(long lockKey) {
        entityManager.createNativeQuery(
                        "SELECT 1 FROM pg_advisory_xact_lock(?1)",
                        Integer.class
                )
                .setParameter(1, lockKey)
                .getSingleResult();
    }
}
