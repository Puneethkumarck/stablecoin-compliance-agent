package dev.stablecoin.agent.ingester.archfixture.controller.application;

import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Violates the ingester's no-controller rule: a controller advice. */
@RestControllerAdvice
public class FixtureControllerAdvice {}
