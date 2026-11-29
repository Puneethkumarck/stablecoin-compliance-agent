# web/app-shell Specification

## Purpose

Defines the web app shell: the React/TypeScript app that later epics add screens to, how it reaches Answering, and how its own build, lint and versions are kept reliable.

## Requirements

### Requirement: The landing page shows whether Answering is reachable
The web app's landing page SHALL request Answering's health endpoint when it loads and SHALL show one of three outcomes: Answering is reachable and up, Answering answered but reports a status other than up (naming that status), or Answering is not reachable. Until the request settles it SHALL show that it is checking.

#### Scenario: Answering is up
- **WHEN** the landing page loads and Answering's health endpoint answers with status `UP`
- **THEN** the page shows that Answering is reachable

#### Scenario: The page asks through the forwarding path
- **WHEN** the landing page loads
- **THEN** its health request goes to Answering's health endpoint under the web app's forwarding path on its own origin, not to an absolute address

#### Scenario: Answering answers but is not up
- **WHEN** the landing page loads and Answering's health endpoint answers with a health status other than `UP`, such as `DOWN`
- **THEN** the page shows that Answering answered but is not up, and names the status

#### Scenario: Answering cannot be reached
- **WHEN** the landing page loads and the health request fails, or the response is not a health status
- **THEN** the page shows that Answering is not reachable

#### Scenario: Request still in flight
- **WHEN** the landing page has loaded and the health request has not settled
- **THEN** the page shows that it is checking Answering

### Requirement: The web app reaches Answering through one configured base URL
The browser SHALL send every request for Answering to one path on the web app's own origin, and the web server SHALL forward that path to Answering at a base URL taken from configuration at start-up, not built into the app. The development server SHALL forward the same path the same way.

#### Scenario: Health through the web app
- **WHEN** the local system is running and a client requests Answering's health endpoint through the web app's forwarding path on the host
- **THEN** it receives Answering's health response with status `UP`

#### Scenario: Base URL comes from configuration
- **WHEN** the web container is started with an Answering base URL in its configuration
- **THEN** its web server forwards the forwarding path to that address, and neither the built app nor its served files contain an Answering address

### Requirement: The web app has no configuration for the ingester
Neither the web app's source, its build output, its web server configuration nor its Compose service SHALL name the ingester or an ingester address. Answering is the only service with an API (ADR 0019).

#### Scenario: Compose service names no ingester
- **WHEN** the resolved Compose configuration of the web service is inspected
- **THEN** it contains no reference to the ingester

#### Scenario: Served files name no ingester
- **WHEN** the files the running web container serves, and its web server configuration, are searched
- **THEN** none of them names the ingester

### Requirement: The web app's build and lint fail on errors
The web app SHALL have a lint step, a type check, its tests and a production build, each of which exits with a failure on any error, including a lint warning.

#### Scenario: Lint error fails
- **WHEN** the web app's source has a lint error or warning
- **THEN** the lint step fails

#### Scenario: Type error fails
- **WHEN** the web app's source has a TypeScript type error
- **THEN** the type check and the production build fail
