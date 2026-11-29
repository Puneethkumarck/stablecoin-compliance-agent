package dev.stablecoin.agent.answering.archfixture.applicationjpa.application;

import jakarta.persistence.EntityManager;

/** Violates the application-persistence rule: an application-layer listener that uses a JPA entity manager. */
public class ListenerUsingEntityManager {

    private final EntityManager entityManager;

    public ListenerUsingEntityManager(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public void onEvent(Object event) {
        entityManager.persist(event);
    }
}
