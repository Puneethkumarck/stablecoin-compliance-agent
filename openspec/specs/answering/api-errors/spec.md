# answering/api-errors Specification

## Purpose

The error response Answering's endpoints return: its shape, the `SCA-ANS-` error codes, the HTTP status for each kind of failure, and what a server-error response may expose.

## Requirements

### Requirement: Errors use one response shape

Every error response for a request that Spring MVC handles in Answering SHALL be a JSON object with `code` (a structured error code), `status` (the HTTP status reason phrase), `message` (a human-readable message) and `details` (field-level errors, or null when there are none). The shape is part of Answering's public API contract.

#### Scenario: An error response has the standard fields
- **WHEN** a request that Spring MVC handles in Answering fails
- **THEN** the response body has `code`, `status`, `message` and `details`, and `status` matches the response's HTTP status

### Requirement: Two responses fall outside the shape

A request that fails before Spring MVC handles it (for example in a servlet filter) SHALL keep Spring Boot's default error response, which E5 revisits with Spring Security. A 406 response SHALL have no body, because the client accepts no JSON.

#### Scenario: A 406 has no body
- **WHEN** a request to a test endpoint accepts only `text/plain`
- **THEN** the response is 406 with an empty body

### Requirement: Answering error codes follow SCA-ANS-NNNN

Every error code Answering returns SHALL have the form `SCA-ANS-NNNN`, a four-digit zero-padded number from 1 to 9999. Codes 0001–0049 are for client errors (4XX) and 0050 onwards for server errors (5XX). A code number outside 1–9999 SHALL be rejected when the code is defined.

#### Scenario: Codes are zero-padded
- **WHEN** error code number 2 is defined
- **THEN** it reads `SCA-ANS-0002`

#### Scenario: Out-of-range codes are rejected
- **WHEN** an error code number of 0, a negative number or a number above 9999 is defined
- **THEN** defining it fails

### Requirement: Invalid requests return 400 with details

When validation of a request fails, Answering SHALL respond 400 with code `SCA-ANS-0001`, the message `Invalid request content`, and `details.errors` listing each invalid item with its messages. This applies to a request body, a path variable, a query parameter or a header, alone or together. A body's errors are keyed by field path. A path, query or header value's errors are keyed by the name the client sent it under.

#### Scenario: A body field fails validation
- **WHEN** a request to a test endpoint sends a body whose required field is blank
- **THEN** the response is 400 with code `SCA-ANS-0001`, and `details.errors` lists that field with its validation message

#### Scenario: A path variable fails validation
- **WHEN** a request to a test endpoint sends a path variable that breaks its size constraint
- **THEN** the response is 400 with code `SCA-ANS-0001`, and `details.errors` lists the path variable's name with its validation message

#### Scenario: A query parameter fails validation
- **WHEN** a request to a test endpoint sends a query parameter that breaks its constraint
- **THEN** the response is 400 with code `SCA-ANS-0001`, and `details.errors` lists the query parameter's name with its validation message

#### Scenario: A header fails validation
- **WHEN** a request to a test endpoint sends a header that breaks its size constraint
- **THEN** the response is 400 with code `SCA-ANS-0001`, and `details.errors` lists the header's name with its validation message

#### Scenario: A body and a parameter fail together
- **WHEN** a request to a test endpoint whose body and query parameter are both constrained sends an invalid value for each
- **THEN** the response is 400 with code `SCA-ANS-0001`, and `details.errors` lists both the body field and the query parameter

### Requirement: An invalid response is a server error

When an endpoint's own return value breaks a constraint declared on it, Answering SHALL respond 500 with code `SCA-ANS-0050`, the message `Internal Server Error` and null `details`, and log it. It is a defect on the server side, not a client error.

#### Scenario: A return value fails validation
- **WHEN** a test endpoint returns a value that breaks the constraint on its return type
- **THEN** the response is 500 with code `SCA-ANS-0050` and message `Internal Server Error`

### Requirement: Web-layer errors keep their status

When the web layer rejects or fails a request on its own, Answering SHALL respond with the status that failure normally has, the standard shape, and the status reason phrase as the message. This covers an unknown path, an unsupported method or media type, an unreadable body, a parameter of the wrong type, and a response it cannot write.

#### Scenario: An unknown path returns 404
- **WHEN** a request is sent to a path that no endpoint serves
- **THEN** the response is 404 with code `SCA-ANS-0002` and message `Not Found`

#### Scenario: An unreadable body returns 400
- **WHEN** a request to a test endpoint sends malformed JSON
- **THEN** the response is 400 with code `SCA-ANS-0001` and message `Bad Request`

### Requirement: Web-layer error codes and messages

A web-layer error SHALL use code `SCA-ANS-0002` for 404, `SCA-ANS-0001` for every other 4XX and `SCA-ANS-0050` for every 5XX. Its message SHALL be the status reason phrase only, so parser or framework internals never reach the client. Every 5XX SHALL be logged on the server.

#### Scenario: A web-layer server error returns a sanitized 500
- **WHEN** a test endpoint fails inside the web layer with a server error (a path variable it declares is missing)
- **THEN** the response is 500 with code `SCA-ANS-0050` and message `Internal Server Error`

### Requirement: Unmapped exceptions return a sanitized 500

Any exception with no specific mapping, including a domain exception that no mapping covers yet, SHALL produce 500 with code `SCA-ANS-0050`, the message `Internal Server Error` and no details. The exception SHALL be logged on the server and its message SHALL NOT appear in the response.

#### Scenario: A domain exception from a controller is mapped
- **WHEN** a test controller throws a domain exception with the message "secret detail"
- **THEN** the response is 500 with code `SCA-ANS-0050`, message `Internal Server Error` and null `details`, and the body does not contain "secret detail"

### Requirement: Health stays outside the error format

The error handling SHALL NOT change the health endpoint's responses.

#### Scenario: Health still reports UP
- **WHEN** Answering has started and the health endpoint is called
- **THEN** it reports `UP` as before
