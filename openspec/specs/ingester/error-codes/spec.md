# ingester/error-codes Specification

## Purpose

The ingester's structured error codes, so its logs and failure events name errors in the same `SCA-` scheme as Answering, even though the ingester serves no API and its domain exceptions carry no code.

## Requirements

### Requirement: Ingester error codes follow SCA-ING-NNNN

Every error code the ingester defines SHALL have the form `SCA-ING-NNNN`, a four-digit zero-padded number from 1 to 9999. A code number outside 1–9999 SHALL be rejected when the code is defined.

#### Scenario: Codes are zero-padded
- **WHEN** error code number 51 is defined in the ingester
- **THEN** it reads `SCA-ING-0051`

#### Scenario: Out-of-range codes are rejected
- **WHEN** an ingester error code number of 0, a negative number or a number above 9999 is defined
- **THEN** defining it fails

### Requirement: Ingester codes need no web layer

The ingester's error codes SHALL be usable from its domain code with no dependency on application or web classes, because the ingester has no API and no exception handler (ADR 0019).

#### Scenario: Error codes pass the domain rules
- **WHEN** `check` runs on the ingester with its error codes in place
- **THEN** the dependency-direction and domain Spring rules pass, and the error codes depend on no application or web class
