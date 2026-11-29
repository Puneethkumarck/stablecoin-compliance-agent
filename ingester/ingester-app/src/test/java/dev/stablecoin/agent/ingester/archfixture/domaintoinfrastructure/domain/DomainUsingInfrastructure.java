package dev.stablecoin.agent.ingester.archfixture.domaintoinfrastructure.domain;

import dev.stablecoin.agent.ingester.archfixture.domaintoinfrastructure.infrastructure.InfrastructureTarget;

/** Violates the dependency direction: the domain uses infrastructure. */
public class DomainUsingInfrastructure {
    private InfrastructureTarget target;
}
