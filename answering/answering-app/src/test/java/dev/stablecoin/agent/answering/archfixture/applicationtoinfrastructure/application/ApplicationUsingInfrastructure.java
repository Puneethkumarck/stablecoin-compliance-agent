package dev.stablecoin.agent.answering.archfixture.applicationtoinfrastructure.application;

import dev.stablecoin.agent.answering.archfixture.applicationtoinfrastructure.infrastructure.InfrastructureTarget;

/** Violates the dependency direction: application uses infrastructure. */
public class ApplicationUsingInfrastructure {
    private InfrastructureTarget target;
}
