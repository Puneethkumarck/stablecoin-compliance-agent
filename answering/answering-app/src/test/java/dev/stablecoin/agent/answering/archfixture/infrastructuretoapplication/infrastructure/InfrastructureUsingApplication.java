package dev.stablecoin.agent.answering.archfixture.infrastructuretoapplication.infrastructure;

import dev.stablecoin.agent.answering.archfixture.infrastructuretoapplication.application.ApplicationTarget;

/** Violates the dependency direction: infrastructure uses application. */
public class InfrastructureUsingApplication {
    private ApplicationTarget target;
}
