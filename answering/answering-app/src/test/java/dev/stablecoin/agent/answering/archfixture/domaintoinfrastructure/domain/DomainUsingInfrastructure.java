package dev.stablecoin.agent.answering.archfixture.domaintoinfrastructure.domain;

import dev.stablecoin.agent.answering.archfixture.domaintoinfrastructure.infrastructure.InfrastructureTarget;

/** Violates the dependency direction: the domain uses infrastructure. */
public class DomainUsingInfrastructure {
    private InfrastructureTarget target;
}
