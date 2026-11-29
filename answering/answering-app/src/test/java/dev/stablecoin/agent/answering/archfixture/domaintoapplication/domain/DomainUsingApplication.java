package dev.stablecoin.agent.answering.archfixture.domaintoapplication.domain;

import dev.stablecoin.agent.answering.archfixture.domaintoapplication.application.ApplicationTarget;

/** Violates the dependency direction: the domain uses application. */
public class DomainUsingApplication {
    private ApplicationTarget target;
}
