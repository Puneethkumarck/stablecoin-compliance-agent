package dev.stablecoin.agent.answering.archfixture.domainspring.domain;

import org.springframework.http.HttpStatus;

/** Violates the domain Spring allowlist: uses a Spring web type. */
public class DomainUsingSpringWeb {
    private HttpStatus status;
}
