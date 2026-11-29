package dev.stablecoin.agent.ingester.archfixture.controller.application;

import org.springframework.web.bind.annotation.RestController;

/** Violates the ingester's no-controller rule: a REST controller. */
@RestController
public class FixtureRestController {}
