package dev.stablecoin.agent.ingester.archfixture.applicationtoinfrastructure.application;

import dev.stablecoin.agent.ingester.archfixture.applicationtoinfrastructure.infrastructure.InfrastructureTarget;

/** Violates the dependency direction: application uses infrastructure. */
public class ApplicationUsingInfrastructure {
    private InfrastructureTarget target;
}
