package dev.stablecoin.agent.ingester.archfixture.publicadapter.infrastructure;

import dev.stablecoin.agent.ingester.archfixture.publicadapter.domain.PublicAdapterPort;

/** Violates adapter visibility: a public adapter of a domain port. */
public class PublicAdapter implements PublicAdapterPort {}
