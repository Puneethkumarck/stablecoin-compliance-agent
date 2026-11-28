# Coding Standards for the Backend

> Mandatory rules for coding agents developing the Stablecoin Regulation Compliance Agent backend (two Java/Spring Boot deployables, the ingester and Answering, in one Gradle build; see [project-structure.md](project-structure.md)).

**Stack:** Java 25, Spring Boot 4.2, Gradle (Kotlin DSL), PostgreSQL + pgvector + full-text search, Flyway, Spring AI (model connection and vector search only), MapStruct, Lombok
**Architecture:** Hexagonal (Ports & Adapters) + DDD. The two deployables are linked only by events on Kafka (ingester → Answering).

For project layout see [project-structure.md](project-structure.md). For testing see [testing-standards.md](testing-standards.md). For tech stack see [tech-stack.md](tech-stack.md). For the full doc index see [README.md](README.md).

---

## Table of Contents

1. [Architecture: Hexagonal (Ports and Adapters)](#1-architecture-hexagonal-ports-and-adapters)
2. [Domain Layer](#2-domain-layer)
3. [Application Layer](#3-application-layer)
4. [Infrastructure Layer](#4-infrastructure-layer)
5. [Object Mapping](#5-object-mapping)
6. [Java Conventions](#6-java-conventions)
7. [API Design](#7-api-design)
8. [Domain Events](#8-domain-events)
9. [Security](#9-security)
10. [Quick Reference Checklist](#10-quick-reference-checklist)

---

## 1. Architecture: Hexagonal (Ports and Adapters)

The backend follows a strict three-layer package structure under each deployable's package, `dev.stablecoin.agent.ingester` or `dev.stablecoin.agent.answering` (written `{service.package}` below):

```
{service.package}
  ├── domain/           # Core business logic, services, models, ports
  ├── application/      # Input adapters: REST controllers, scheduled jobs
  └── infrastructure/   # Output adapters: database, external HTTP clients, model connection
```

Retrieval, filtering, claim checking, Gap handling and Cross-reference following are our own domain code. Spring AI appears only inside infrastructure adapters (model connection, vector search) behind domain ports; no framework RAG or agent abstractions ([ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md)).

### Dependency Direction

```
application → domain ← infrastructure
```

**Rules:**
- `domain` MUST NOT import from `application` or `infrastructure`.
- `domain` services and handlers use Spring for DI (`@Component`, `@Service`) and transactions (`@Transactional`). This is an accepted pragmatic choice.
- `domain` models (entities, value objects, enums) MUST NOT import Spring. Only Lombok is allowed on models.
- `application` depends on `domain`. It maps API models to domain models and delegates.
- `infrastructure` depends on `domain`. It implements domain repository ports and external integrations.

### Annotation Split Across Layers

| Layer | On Records/Models | On Services/Handlers/Adapters |
|-------|-------------------|-------------------------------|
| **Domain** | `@Builder(toBuilder = true)` on records; `@Getter` on enums with fields | `@Component`, `@Service`, `@RequiredArgsConstructor`, `@Slf4j`, `@Transactional` |
| **Application** | `@Builder` on DTOs, Jakarta Validation annotations | `@RestController`, `@RestControllerAdvice`, `@Validated`, `@RequiredArgsConstructor`, `@Slf4j` |
| **Infrastructure** | N/A | `@Repository`, `@Component`, `@Entity`, `@Table`, `@Column`, `@RequiredArgsConstructor` (adapters implementing domain ports are package-private) |

**Critical rule:** No JPA annotations (`@Entity`, `@Table`, `@Column`) ever appear in the domain layer.

---

## 2. Domain Layer

### 2.1 Domain Models

Domain models are **Java records with `@Builder(toBuilder = true)`**. This is the default for aggregates, entities, value objects and commands. State transitions are methods on the record that return a new instance.

#### Value Objects (Records)

```java
public record ProvisionPath(List<String> segments) {}
```

#### Aggregates (Records with Builder)

```java
@Builder(toBuilder = true)
public record Question(
        UUID id,
        UUID tenantId,
        Status status,
        String text,
        LocalDate asOfDate) {

    public Question answered() {
        if (status != RUNNING) {
            throw new QuestionStateTransitionException(id, status, ANSWERED);
        }
        return toBuilder().status(ANSWERED).build();
    }

    public Question failed() { ... }
}
```

**Rules:**
- Domain models are immutable records. State transitions return new instances via `toBuilder()`; never mutate in place.
- Guard simple lifecycles with explicit checks in the transition method. Reach for the optional `StateMachine` pattern (§2.5) only when an aggregate has a genuinely complex lifecycle.
- Enums for statuses, types, and fixed classifications. Use `@Getter` and `@RequiredArgsConstructor` on enums with fields.
- No JPA annotations in domain models. Entity mapping belongs in `infrastructure`.
- No Spring annotations on domain models. Only Lombok (`@Builder`, `@Getter`, `@RequiredArgsConstructor`, `@Slf4j`).

### 2.2 Repository Ports

Define repository interfaces in the domain layer. Implementation is in `infrastructure`.

```java
// domain/{aggregate}/{Aggregate}Repository.java — plain interface, no annotations
public interface QuestionRepository {
    Optional<Question> findById(UUID id);
    List<Question> findAllByStatus(Status status);
    Question save(Question question);
    List<Question> saveAll(List<Question> questions);
}
```

### 2.3 Domain Services and Handlers

Services orchestrate domain logic. They use Spring for DI and transactions, and Lombok for boilerplate.

```java
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionCreationService {
    private final QuestionRepository questionRepository;
    private final AssumptionResolver assumptionResolver;
}
```

#### Command Handler Pattern

`@Transactional` goes directly on the command handler or service method that forms the transaction boundary. Do not introduce a separate `TransactionalProxy` class.

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class QuestionCommandHandler {
    private final QuestionRepository questionRepository;

    @Transactional
    public Question addAssumption(UUID questionId, Assumption assumption) {
        var question = questionRepository
            .findById(questionId)
            .orElseThrow(() -> new QuestionNotFoundException(questionId));

        return questionRepository.save(question.requeueWith(assumption));
    }
}
```

**Allowed Spring annotations in domain services/handlers:**
- `@Component`, `@Service` — DI registration
- `@Transactional`, `@Transactional(propagation = REQUIRES_NEW)` — transaction management, placed directly on the handler/service
- `@RequiredArgsConstructor` — constructor injection

**NOT allowed in domain:**
- `@RestController`, `@GetMapping`, etc. (application layer)
- `@Entity`, `@Table`, `@Column` (infrastructure layer)
- `@Autowired` (use `@RequiredArgsConstructor`)

### 2.4 Domain Interfaces (Ports)

Ports are plain interfaces in the domain layer. Infrastructure adapters implement them (package-private). This applies equally to external sources, the model connection and vector search.

```java
public interface TenantProfileProvider {
    Optional<TenantProfile> getByTenantId(TenantId tenantId);
}
```

### 2.5 State Machine (Optional Pattern)

Not the default. Use this only for an aggregate with a genuinely complex lifecycle (many states, many allowed transitions); simple lifecycles use guarded `toBuilder()` transitions as in §2.1. If used, the type-safe `StateMachine<S, T>` lives in `domain/statemachine/` and uses only Lombok, and the aggregate remains an immutable record.

```java
@Builder
@RequiredArgsConstructor
public class StateMachine<S extends Enum<?>, T extends StateProvider<S>> {

    @Singular
    private final Map<StateTransition<S>, Function<T, StateChangedEvent>> transitions;
    private final BiFunction<T, S, StateMachineException> transitionExceptionProvider;

    public Function<T, StateChangedEvent> getTransitionAction(T subject, S toState) {
        var currentState = subject.getCurrentState();
        var transition = new StateTransition<>(currentState, toState);
        if (!transitions.containsKey(transition)) {
            throw transitionExceptionProvider.apply(subject, toState);
        }
        return transitions.get(transition);
    }
}
```

#### Supporting Types

```java
// Entity must implement this to expose current state
public interface StateProvider<S> {
    S getCurrentState();
    Object getIdentifier();
}

// Transition key
record StateTransition<T extends Enum<?>>(T from, T to) {}

// Marker interface for state change events (in-process only)
public interface StateChangedEvent {}
```

Each type above goes in its own file (one public type per file, §6.8).

#### Defining Transitions Declaratively

```java
private static final StateMachine<Status, Question> stateMachine =
    StateMachine.<Status, Question>builder()
        .withExceptionProvider(QuestionStateMachineException::new)
        .withTransition(ASKED, QUEUED, Question::onQueued)
        .withTransition(QUEUED, RUNNING, Question::onRunning)
        .withTransitionsFrom(RUNNING, Set.of(NEEDS_CLARIFICATION, ANSWERED, FAILED), Question::onRunEnded)
        .withTransition(NEEDS_CLARIFICATION, QUEUED, Question::onAssumptionAdded)
        .build();
```

**Rules (when the pattern is used):**
- The aggregate record implements `StateProvider<Status>` to expose its current state.
- Invalid transitions throw a domain-specific `StateMachineException`.
- Transition actions return `StateChangedEvent` (or `null` for silent transitions). Publishing it, if anything consumes it, is in-process (§8).
- State transitions return new instances (immutable), not mutate in place.

### 2.6 Error Handling

#### Domain Exceptions

Domain exceptions are plain `RuntimeException` subclasses with a contextual message. They carry **no error-code field**; the `GlobalExceptionHandler` (§3.2) maps each exception type to an HTTP status and error code.

```java
public class QuestionNotFoundException extends RuntimeException {
    public QuestionNotFoundException(UUID questionId) {
        super("Could not find question with id: " + questionId);
    }
}
```

```java
public class QuestionStateTransitionException extends RuntimeException {
    public QuestionStateTransitionException(UUID questionId, Status from, Status to) {
        super("Question %s cannot move from %s to %s".formatted(questionId, from, to));
    }
}
```

#### Error Code Convention

Use structured error codes: `SCA-{AREA}-{NNNN}` (4-digit, zero-padded). The prefix is `SCA`. The area is the deployable that raises the error: `ING` (ingester) or `ANS` (Answering). Each deployable has its own `ErrorCodes` class with its area fixed, e.g. `SCA-ANS-0002`.

```java
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {
    // Client exceptions (4XX) — codes 0001-0049
    public static final String BAD_REQUEST_CODE = code(1);
    public static final String NOT_FOUND_CODE = code(2);
    public static final String FORBIDDEN_CODE = code(3);
    public static final String IDEMPOTENCY_EXCEPTION = code(6);
    public static final String CONFLICT_CODE = code(7);

    // Server exceptions (5XX) — codes 0050+
    public static final String INTERNAL_ERROR_CODE = code(50);
    public static final String EXTERNAL_SERVICE_ERROR = code(51);

    static String code(int number) {
        if (number > 9999) {
            throw new IllegalArgumentException("Cannot create error code with more than 4 digits");
        }
        return "SCA-ANS-%04d".formatted(number); // SCA-ING-%04d in the ingester
    }
}
```

---

## 3. Application Layer

### 3.1 REST Controllers

Controllers are **thin**. They validate input, map DTOs, delegate to domain, and map responses.

```java
@RestController
@RequestMapping("/api/{domain}/{resource}")
@RequiredArgsConstructor
@Slf4j
public class QuestionController {
    private final QuestionCommandHandler commandHandler;
    private final QuestionQueryHandler queryHandler;
    private final QuestionRequestMapper requestMapper;
    private final QuestionResponseMapper responseMapper;

    @PostMapping
    @ResponseStatus(CREATED)
    @RolesAllowed(Roles.QUESTION_WRITE)
    public QuestionResponse create(
            @Valid @RequestBody CreateQuestionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        var command = requestMapper.toDomain(request, user);
        var question = commandHandler.create(command);
        return responseMapper.toApi(question);
    }

    @GetMapping("/{id}")
    @RolesAllowed(Roles.QUESTION_READ)
    public QuestionResponse findById(@PathVariable UUID id) {
        return responseMapper.toApi(queryHandler.findById(id));
    }
}
```

**Rules:**
- Use `@Valid` for request validation. Validation rules live on the API model in the `-api` module.
- Use role-based access control annotations (`@RolesAllowed`).
- Use `@AuthenticationPrincipal` for the authenticated user, not servlet-level access.
- Custom argument resolvers for cross-cutting concerns (e.g., `@ExtractedRequestMetadata`).

### 3.2 Global Exception Handler

```java
@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    @ResponseStatus(BAD_REQUEST)
    @ExceptionHandler(BindException.class)
    public ApiError handleBindException(BindException ex) {
        var errors = ex.getBindingResult().getFieldErrors().stream()
            .collect(Collectors.groupingBy(
                FieldError::getField,
                Collectors.mapping(ObjectError::getDefaultMessage, Collectors.toList())));
        return toErrorWithDetail("Invalid request content", BAD_REQUEST_CODE, BAD_REQUEST, errors);
    }

    @ResponseStatus(BAD_REQUEST)
    @ExceptionHandler(ConstraintViolationException.class)
    public ApiError handleConstraintViolation(ConstraintViolationException ex) { ... }

    @ResponseStatus(BAD_REQUEST)
    @ExceptionHandler({QuestionStateTransitionException.class, UnsupportedJurisdictionException.class})
    public ApiError handleBusinessExceptions(Exception ex) {
        return toError(ex, BAD_REQUEST_CODE, BAD_REQUEST);
    }

    @ResponseStatus(NOT_FOUND)
    @ExceptionHandler(EntityNotFoundException.class)
    public ApiError handleNotFound(Exception ex) {
        return toError(ex, NOT_FOUND_CODE, NOT_FOUND);
    }

    @ResponseStatus(FORBIDDEN)
    @ExceptionHandler(AccessDeniedException.class)
    public ApiError handleForbidden(Exception ex) {
        return toError(ex, FORBIDDEN_CODE, FORBIDDEN);
    }

    @ResponseStatus(CONFLICT)
    @ExceptionHandler(IdempotencyException.class)
    public ApiError handleConflict(Exception ex) {
        return toError(ex, CONFLICT_CODE, CONFLICT);
    }

    @ResponseStatus(INTERNAL_SERVER_ERROR)
    @ExceptionHandler(ExternalServiceException.class)
    public ApiError handleExternalService(Exception ex) {
        log.error("External service error: ", ex);
        return toError(INTERNAL_SERVER_ERROR.getReasonPhrase(), INTERNAL_ERROR_CODE, INTERNAL_SERVER_ERROR);
    }

    private ApiError toError(Exception ex, String code, HttpStatus status) {
        return toError(ofNullable(ex.getMessage()).orElse(status.getReasonPhrase()), code, status);
    }

    private ApiError toError(String message, String code, HttpStatus status) {
        var finalMessage = status.is5xxServerError() ? status.getReasonPhrase() : message;
        return ApiError.builder()
            .code(code)
            .status(status.getReasonPhrase())
            .message(finalMessage)
            .build();
    }
}
```

**Pattern:** Map each domain exception to exactly one HTTP status and error code here; exceptions themselves carry no code. Never expose 5XX error details to clients — log them and return the generic status phrase.

### 3.3 Message Listeners

Answering's Kafka listeners (`@KafkaListener`) live in `application/stream/`. A listener only deserializes, skips duplicates by `X-Event-Id`, and hands the event to a domain handler; it holds no business logic.

### 3.4 Scheduled Jobs

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class RetryFailedQuestionsJob {
    private final QuestionCommandHandler commandHandler;

    @Scheduled(cron = "${jobs.retry-failed.cron}")
    public void execute() {
        commandHandler.retryFailed();
    }
}
```

**Rules:**
- Use `@Scheduled` for cron-based processing.
- Jobs query for entities in a specific state and delegate to domain handlers.
- Keep job classes to a single method call.

---

## 4. Infrastructure Layer

### 4.1 Database (JPA)

JPA entities are **separate classes** from domain models. They live in `infrastructure/db/{aggregate}/`.

#### JPA Entity

```java
@Entity
@Table(name = "question")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Builder(toBuilder = true)
@ToString(onlyExplicitlyIncluded = true)
public class QuestionEntity {

    @Id
    @Column(nullable = false, updatable = false)
    @ToString.Include
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = true)
    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(nullable = false, updatable = false)
    private String text;

    @Column(nullable = false, updatable = false)
    private LocalDate asOfDate;

    @JdbcTypeCode(JSON)
    @Column(columnDefinition = "json", nullable = false, updatable = true)
    private AssumptionsEmbeddable assumptions;

    @OneToMany(fetch = LAZY, cascade = ALL, orphanRemoval = true)
    @JoinColumn(name = "question_id", updatable = false)
    private List<QuestionStatusHistoryEntity> statusHistory;
}
```

**JPA Entity conventions:**
- `@NoArgsConstructor` + `@AllArgsConstructor` + `@Builder(toBuilder = true)` for Hibernate compatibility
- `@Getter` + `@Setter` (JPA requires setters)
- `@ToString(onlyExplicitlyIncluded = true)` — include only the primary key, to avoid lazy-loading triggers
- UUID columns: match the column type declared in the migration.
    - When the migration uses PostgreSQL's native `UUID` type (this project's default — see V1 migrations), do **NOT** annotate with `@JdbcTypeCode(VARCHAR)`. Hibernate 7's default UUID mapping (`Types#OTHER` → native `uuid`) is correct; adding `@JdbcTypeCode(VARCHAR)` will fail `ddl-auto: validate` with `wrong column type ... found [uuid (Types#OTHER)], but expecting [varchar(36) (Types#VARCHAR)]`.
    - Only use `@JdbcTypeCode(VARCHAR)` when the column is explicitly declared as `VARCHAR(36)` for portability to non-PostgreSQL databases.
- `@Enumerated(EnumType.STRING)` for all enum columns — never ordinal
- JSON columns with `@JdbcTypeCode(JSON)` for embedded value objects

#### Spring Data Repository

```java
interface QuestionJpaRepository extends JpaRepository<QuestionEntity, UUID> {
    List<QuestionEntity> findAllByStatus(Status status);
    List<QuestionEntity> findAllByTenantIdAndIdIn(UUID tenantId, List<UUID> ids);
}
```

#### Repository Adapter (Implements Domain Port)

```java
@Component
@RequiredArgsConstructor
@Slf4j
class QuestionRepositoryAdapter implements QuestionRepository {
    private final QuestionJpaRepository jpaRepository;
    private final QuestionEntityMapper mapper;

    @Override
    public Question save(Question question) {
        var entity = mapper.mapToEntity(question);
        return mapper.mapToDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<Question> findById(UUID id) {
        return jpaRepository.findById(id)
            .map(mapper::mapToDomain);
    }

    @Override
    public List<Question> findAllByStatus(Status status) {
        return jpaRepository.findAllByStatus(status).stream()
            .map(mapper::mapToDomain).toList();
    }

    @Override
    public List<Question> saveAll(List<Question> questions) {
        var entities = questions.stream().map(mapper::mapToEntity).toList();
        return jpaRepository.saveAll(entities).stream()
            .map(mapper::mapToDomain).toList();
    }
}
```

**Rules:**
- Package-private class visibility — only exposed through the domain port interface
- MapStruct mapper for all entity ↔ domain conversions
- Never return JPA entities from the adapter — always map to domain models

### 4.2 Messaging

The ingester publishes events through the domain `EventPublisher` port; the package-private outbox adapter lives in `infrastructure/messaging/`. Event records live in `ingester-api`, each with a `public static final String TOPIC`. See the [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md). Spring Cloud Stream is not used.

### 4.3 External HTTP Clients

Outbound HTTP (for example fetching Official sources such as EUR-Lex Cellar or the Federal Register API) uses Spring's `RestClient`, wrapped in an infrastructure adapter that implements a domain port. `RestTemplate` is forbidden (deprecated in Boot 4.2), and OpenFeign is not used.

```java
@Configuration
class FederalRegisterClientConfig {

    @Bean
    RestClient federalRegisterRestClient(RestClient.Builder builder,
                                         FederalRegisterSourceProperties props) {
        return builder.baseUrl(props.baseUrl().toString()).build();
    }
}
```

```java
@Component
@RequiredArgsConstructor
@Slf4j
class FederalRegisterAdapter implements OfficialSourceFetcher {
    private final RestClient federalRegisterRestClient;
    private final FederalRegisterDocumentMapper mapper;

    @Override
    public Optional<Snapshot> fetch(OfficialIdentifier identifier) {
        try {
            var response = federalRegisterRestClient.get()
                .uri("/api/v1/documents/{documentNumber}.json", identifier.value())
                .retrieve()
                .body(FederalRegisterDocumentResponse.class);
            return Optional.ofNullable(response).map(mapper::toDomain);
        } catch (HttpClientErrorException.NotFound _) {
            return Optional.empty();
        }
    }
}
```

**Rules:**
- Package: `infrastructure/client/{source}/`
- Adapters are package-private and implement a domain port; they map external response models to domain types and never return external DTOs
- Translate 404 (`HttpClientErrorException.NotFound`) to `Optional.empty()`; translate other failures to a domain exception (e.g. `SourceFetchException`)
- Build each `RestClient` from the auto-configured `RestClient.Builder` in a configuration class inside the same package; never use it outside the adapter's package

---

## 5. Object Mapping

Use **MapStruct** for all layer-boundary mapping. No manual field-by-field mapping.

### Naming Conventions

| Direction | Method Name |
|-----------|-------------|
| API → Domain | `toDomain(apiModel)` |
| Domain → API | `toApi(domainModel)` |
| Domain → Event | `toEvent(domainModel)` |
| External → Domain | `toDomain(externalModel)` |
| Domain → Entity | `mapToEntity(domainModel)` |
| Entity → Domain | `mapToDomain(entity)` |

### MapStruct Mapper Interface

```java
@Mapper(componentModel = "spring")
public interface QuestionResponseMapper {
    QuestionResponse toApi(Question question);

    @Mapping(target = "jurisdictions", source = "assumptions.jurisdictions")
    @Mapping(target = "coin", source = "assumptions.coin")
    QuestionView toView(Question question);
}
```

### Rules

- One mapper interface per concern (e.g., `QuestionRequestMapper`, `VersionEventMapper`)
- `@Mapper(componentModel = "spring")` for Spring-managed injection
- In unit tests, instantiate via `Mappers.getMapper(XxxMapper.class)` or the generated `XxxMapperImpl`
- Use `@Spy` for mapper injection in tests when you need to verify mapper calls

---

## 6. Java Conventions

### 6.1 Language Level

Java 25 with Spring Boot 4.2. Use modern Java features:
- `var` for local variables when the type is obvious
- Records for domain models, value objects, events, commands
- Sealed interfaces for closed hierarchies
- Pattern matching `switch`
- Text blocks
- Unnamed variables (`_`)

### 6.2 Lombok Usage

| Annotation | Where | Purpose |
|------------|-------|---------|
| `@RequiredArgsConstructor` | Services, handlers, adapters | Constructor injection via `private final` fields |
| `@Slf4j` | Services, handlers | Logging via `log.info(...)` |
| `@Builder(toBuilder = true)` | Domain model records | Construction and immutable copy-and-modify |
| `@Builder` | Value objects, DTOs | Object construction |
| `@Getter` | Enums with fields, JPA entities | Field access |
| `@SneakyThrows` | Test methods, domain methods with checked exceptions | Avoid boilerplate |
| `@Singular` | Builder collections (e.g., StateMachine transitions) | Add-one-at-a-time builder |
| `@Data` | **Test utility classes only** | Never in production code |

**Never use:**
- `@Autowired` — always use `@RequiredArgsConstructor`
- `@AllArgsConstructor` in domain models — use records or `@Builder`
- `@Data` in production code
- `@Setter` in domain models — JPA entities only

### 6.3 Dependency Injection

Constructor injection via `@RequiredArgsConstructor` with `private final` fields. No `@Autowired` in production code.

```java
@Component
@RequiredArgsConstructor
public class ProfileAssumptionResolver implements AssumptionResolver {
    private final TenantProfileProvider tenantProfileProvider;
    private final UserProfileProvider userProfileProvider;
}
```

### 6.4 Null Handling

- Use `Optional` for return types that may not have a value
- Never return `null` from repository lookups — return `Optional`
- Use `ofNullable()` when bridging nullable external data
- Throw domain-specific exceptions instead of returning null

### 6.5 Naming

| Element | Convention | Example |
|---------|-----------|---------|
| Package | lowercase, singular | `domain.question.model.core` |
| Class | PascalCase | `QuestionCreationService` |
| Interface | PascalCase, no `I` prefix | `QuestionRepository` |
| Method | camelCase, verb-first | `findAllByStatus` |
| Constant | SCREAMING_SNAKE_CASE | `MAX_CROSS_REFERENCE_DEPTH` |
| Test method | `should{Action}{Condition}` | `shouldThrowExceptionIfQuestionNotFound` |
| Fixture constant | `SOME_*` or descriptive | `SOME_QUESTION_REQUEST`, `NEW_QUESTION` |
| Fixture builder | `{concept}Builder()` | `questionBuilder()`, `profileBuilder()` |
| Error code | `SCA-{AREA}-{NNNN}` | `SCA-ANS-0001`, `SCA-ING-0051` |

#### Ubiquitous Language

Names in code (packages, types, methods, fields, tables, API fields) MUST use the glossary in [CONTEXT.md](../../CONTEXT.md): for example `Instrument`, `Provision`, `Passage`, `Citation`, `Jurisdiction`. Do not use the synonyms that file lists under _Avoid_ (e.g. `Document`, `Chunk`, `Clause`, `Country`/`Region`). If a concept has no glossary term, add one to CONTEXT.md before naming it in code.

### 6.6 Import Order

```java
import static ...;         // Static imports first

import {service.package}...;  // Internal imports
import com.other...;       // Third-party imports under com
import lombok...;          // Other third-party imports (any package not listed here)
import java...;            // Java standard library
import jakarta...;         // Jakarta imports
import org...;             // Framework imports (Spring, JUnit, etc.)
```

Spotless enforces this order (`importOrder` in `sca.java-conventions`): static imports, a blank line, then one block in the order above. `./gradlew spotlessApply` fixes it.

**Import every type; never write a fully qualified name in code.** Spotless enforces this: `spotlessCheck` fails on a fully qualified type name or an unused import, and `./gradlew spotlessApply` rewrites the name as an import. The one exception is two types with the same simple name in one file, where the compiler needs one of them qualified.

**Prefer static imports.** Reference static members — constants (`HttpStatus.CREATED`, `MediaType.APPLICATION_JSON`, `RoundingMode.HALF_UP`), enum values (`PolicyVerdict.REJECTED`), and static methods (`Objects.requireNonNull`, `UuidCreator.getTimeOrderedEpoch`) — via `import static` and use the bare name (`CREATED`, `requireNonNull`).

```java
// BAD
return ResponseEntity.status(HttpStatus.CREATED).body(...);
// GOOD
import static org.springframework.http.HttpStatus.CREATED;
return ResponseEntity.status(CREATED).body(...);
```

**Exception — name collisions:** when two static members share a simple name, static-importing both is impossible/ambiguous, so keep those qualified. This applies to `List.of` / `Map.of` / `Set.of` (all `of`), multiple `.now()` (`Instant`/`LocalDate`/`Clock`), `.valueOf()`, etc. The compiler is the backstop: if a static import collides or makes a call ambiguous, leave it qualified.

### 6.7 Comments & Self-Documenting Code

Code must document itself. Names carry the intent — not comments.

- **No Javadoc** (`/** ... */`) anywhere — not on classes, methods, fields, or packages.
- **No explanatory comments** in production code (`//` or `/* */`), no `// TODO`/`// FIXME`, and no commented-out code.
- The **only** comments allowed in the entire codebase are the BDD markers in tests: `// given`, `// when`, `// then`. Nothing else.
- If you feel the need to write a comment to explain *what* code is doing, that is a signal to **rename a method/variable or extract a well-named method** instead. Express intent in code, not prose.

```java
// BAD — Javadoc + explanatory comment
/** Decorates the call with the circuit breaker and maps failures. */
private <T> T call(Supplier<T> supplier) {
    // breaker open -> unavailable
    if (breaker.isOpen()) { ... }
}

// GOOD — self-documenting names, no comments
private <T> T guardedCall(Supplier<T> supplier) {
    return failClosedOnCircuitOpen(supplier);
}
```

### 6.8 One Public Type per File

Each file declares exactly one public top-level type (class, record, interface or enum), named after the file. Code samples in these docs that show several types together are for brevity only.

---

## 7. API Design

### 7.1 Request Validation

- Use Jakarta Bean Validation on API models in the `-api` module (`@NotNull`, `@NotBlank`, `@Valid`, `@Pattern`)
- Custom validators implement `ConstraintValidator`
- Centralize error message constants in `ErrorMessages` class

```java
public record CreateQuestionRequest(
    @NotBlank String text,
    @NotNull LocalDate asOfDate,
    UUID profileId,
    @Valid @NotNull AssumptionsRequest assumptions
) {}
```

### 7.2 Money Representation

Not adopted: this project doesn't handle money. If amounts ever appear (for example, a reserve threshold in a coin fact), use `BigDecimal`, never `double` or `float`.

### 7.3 Idempotency

- Support idempotency keys for create operations via request headers
- Map idempotency keys through the full stack to the domain layer
- Return the existing result for duplicate idempotency keys, not a new creation

### 7.4 API Error Response Format

```java
@Builder
public record ApiError(
    String code,       // Structured error code: SCA-{AREA}-{NNNN}
    String status,     // HTTP status reason phrase
    String message,    // Human-readable message (sanitized for 5XX)
    Detail details     // Optional validation details
) {
    @Builder
    public record Detail(
        String documentLink,
        Map<String, List<String>> errors
    ) {}
}
```

---

## 8. Domain Events

Cross-deployable events go through the transactional outbox to Kafka (engineering-decisions ADR-006). Inside one deployable, where decoupling is genuinely needed, use in-process domain events published with Spring's `ApplicationEventPublisher`.

### 8.1 Event/Command Naming

| Category | Pattern | Example |
|----------|---------|---------|
| Commands | `Create{Entity}Command`, `Trigger{Action}Command` | `CreateQuestionCommand` |
| State events | `{Entity}StateChangedEvent` | `QuestionStateChangedEvent` |

Events and commands are immutable records using domain-level types (not primitives) for structured data.

---

## 9. Security

- Role-based access via Spring Security (`@RolesAllowed`, custom role annotations)
- Define roles as constants in `application/security/Roles.java`
- Never expose internal error details in 5XX responses
- Sanitize all user input before logging

---

## 10. Quick Reference Checklist

Before submitting code, verify:

- [ ] Domain models have zero Spring imports (Lombok only)
- [ ] Domain services/handlers use only `@Component`/`@Service`/`@Transactional` from Spring
- [ ] Domain layer does not import from `application` or `infrastructure`
- [ ] All mapping uses MapStruct, not manual field copying
- [ ] Repository interfaces are in `domain`, implementations in `infrastructure/db`
- [ ] Domain models are records with `@Builder(toBuilder = true)`; transitions return new instances
- [ ] `@Transactional` sits directly on command handlers/services (no TransactionalProxy)
- [ ] Infrastructure adapters implementing domain ports are package-private
- [ ] Outbound HTTP uses `RestClient` inside an adapter; no `RestTemplate`, no Feign
- [ ] Spring AI used only for the model connection and vector search; no framework RAG/agent abstractions
- [ ] Names follow the [CONTEXT.md](../../CONTEXT.md) glossary and avoid its _Avoid_ synonyms
- [ ] One public type per file
- [ ] Constructor injection via `@RequiredArgsConstructor`, no `@Autowired` in production code
- [ ] Domain exceptions are plain `RuntimeException` subclasses with contextual messages and no error-code field
- [ ] JPA entities are separate from domain models
- [ ] Repository adapters map Entity ↔ Domain in both directions
- [ ] Controllers are thin: validate, map, delegate, respond
- [ ] Error codes (assigned in `GlobalExceptionHandler`) follow `SCA-{AREA}-{NNNN}` format
- [ ] 5XX responses never expose internal error details
- [ ] Tests follow [testing-standards.md](testing-standards.md)
