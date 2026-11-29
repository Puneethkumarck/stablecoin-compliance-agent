package dev.stablecoin.agent.ingester.archfixture.domaintoapplication.domain;

import dev.stablecoin.agent.ingester.archfixture.domaintoapplication.application.ApplicationTarget;

/** Violates the dependency direction: the domain uses application. */
public class DomainUsingApplication {
    private ApplicationTarget target;
}
