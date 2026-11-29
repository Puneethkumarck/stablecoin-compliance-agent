package dev.stablecoin.agent.ingester.archfixture.infrastructuretoapplication.infrastructure;

import dev.stablecoin.agent.ingester.archfixture.infrastructuretoapplication.application.ApplicationTarget;

/** Violates the dependency direction: infrastructure uses application. */
public class InfrastructureUsingApplication {
    private ApplicationTarget target;
}
