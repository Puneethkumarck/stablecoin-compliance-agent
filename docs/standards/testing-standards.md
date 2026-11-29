# Testing Standards

> Mandatory testing rules for the Java/Spring Boot backend deployables (the ingester and Answering). Each has its own test source sets. Integration tests that cross the event link use a Testcontainers Kafka broker; in the ingester's tests keep completed outbox records (`delete-completed-records: false`) so they can be asserted, and give each run a random consumer group.
> Agents: follow these rules exactly. Every pattern is extracted from production codebases.

For coding standards see [coding-standards.md](coding-standards.md). For project structure see [project-structure.md](project-structure.md). For the full doc index see [README.md](README.md).

---

## Table of Contents

- [GOLDEN RULE: Build Expected Object + Single Recursive Comparison](#golden-rule)
- [1. Test Strategy Overview](#1-test-strategy-overview)
- [2. Test Naming Conventions](#2-test-naming-conventions)
- [3. Test Structure: Given / When / Then](#3-test-structure-given--when--then)
- [4. Mocking: BDD Mockito](#4-mocking-bdd-mockito)
- [5. Test Fixtures & Builders](#5-test-fixtures--builders)
- [6. Assertions](#6-assertions)
- [7. Parameterized Tests](#7-parameterized-tests)
- [8. Test Base Class Hierarchy](#8-test-base-class-hierarchy)
- [9. Business Test Setup](#9-business-test-setup)
- [10. Architecture Test (MANDATORY)](#10-architecture-test-mandatory)
- [11. TestUtils (MANDATORY)](#11-testutils-mandatory)
- [12. Test Data Isolation](#12-test-data-isolation)
- [13. Coverage & Quality Gates](#13-coverage--quality-gates)
- [14. Anti-Patterns Summary](#14-anti-patterns-summary)
- [15. Testing Model-Backed Code](#15-testing-model-backed-code)

---

<a id="golden-rule"></a>
## GOLDEN RULE: Build Expected Object + Single Recursive Comparison (MANDATORY)

**Every test that verifies an object result MUST construct an expected object and compare with a single `assertThat(...).usingRecursiveComparison()`.** Multiple `assertThat` calls on individual fields are FORBIDDEN.

This applies to ALL test types: domain model tests, mapper tests, service tests, handler tests, integration tests.

### The Pattern

```java
// 1. Build expected object using toBuilder(), factory, or constructor
var expected = input.toBuilder()
        .status(NEW_STATUS)
        .build();

// 2. Single assertion with recursive comparison
assertThat(result)
        .usingRecursiveComparison()
        .ignoringFields("generatedId", "createdAt")   // only non-deterministic fields
        .isEqualTo(expected);
```

### Why

- Multiple scattered asserts create **incomplete verification** — if the method changes a field you didn't assert on, the test still passes silently
- A single recursive comparison catches **every field change**, making tests fail-fast on regressions
- Building the expected object makes the test **self-documenting**

### FORBIDDEN vs REQUIRED

```java
// FORBIDDEN: multiple asserts on individual fields
var result = quote.lock();
assertThat(result.status()).isEqualTo(LOCKED);        // NEVER DO THIS
assertThat(result.quoteId()).isEqualTo(quoteId);      // NEVER DO THIS
assertThat(result.amount()).isEqualTo(amount);         // NEVER DO THIS

// REQUIRED: build expected object + single recursive comparison
var result = quote.lock();
var expected = quote.toBuilder().status(LOCKED).build();
assertThat(result)
        .usingRecursiveComparison()
        .ignoringFields("lockedAt")
        .isEqualTo(expected);
```

### How to Build the Expected Object

| Scenario | Technique |
|---|---|
| State transition on existing object | `input.toBuilder().status(NEW_STATUS).build()` |
| Factory method creates new object | `Entity.builder().field1(val1).field2(val2).status(INITIAL).build()` |
| Mapper transforms input to output | `ExpectedType.builder().mappedField1(source.field1()).build()` |
| Handler saves mutated entity | Clone fixture via `toBuilder()`, apply same domain operation |

### Applies to Every Layer

**Domain model test:**
```java
var result = Question.ask(tenantId, text, asOfDate);
var expected = Question.builder()
        .tenantId(tenantId).text(text).asOfDate(asOfDate)
        .status(ASKED).build();
assertThat(result).usingRecursiveComparison()
        .ignoringFields("id", "createdAt").isEqualTo(expected);
```

**Mapper test:**
```java
var result = mapper.toDomain(apiEvent);
var expected = VersionParsed.builder()
        .versionId(UUID.fromString(apiEvent.versionId()))
        .fingerprint(new Fingerprint(apiEvent.fingerprint())).build();
assertThat(result).usingRecursiveComparison().isEqualTo(expected);
```

**Handler test (interaction verification):**
```java
var expectedQuestion = question.requeueWith(SOME_ASSUMPTION);
then(questionRepository).should().save(eqIgnoringTimestamps(expectedQuestion));
```

**Integration test (controller response):**
```java
var response = objectMapper.readValue(mvcResult.getResponse().getContentAsString(), QuestionView.class);
var expected = QuestionView.builder().id(questionId).status("ASKED").asOfDate(SOME_AS_OF_DATE).build();
assertThat(response).usingRecursiveComparison()
        .ignoringFields("createdAt", "updatedAt").isEqualTo(expected);
```

### Narrow Exceptions (the ONLY cases where individual asserts are allowed)

| Case | Why Allowed | Example |
|---|---|---|
| Exception assertions | No object to compare | `assertThatThrownBy(...).isInstanceOf(...).hasMessage(...)` |
| Single boolean/primitive returns | Trivial comparison | `assertThat(result.isValid()).isTrue()` |
| Collection size + containment | AssertJ collection API | `assertThat(list).hasSize(3).containsOnly(a, b, c)` |
| Single enum/string mapping | One-to-one test | `assertThat(mapper.map(INPUT)).isEqualTo(OUTPUT)` |
| Optional presence checks | Wrapper, not domain object | `assertThat(result).isPresent().hasValue(expected)` |

---

## 1. Test Strategy Overview

The project uses **four physically separated test source sets**:

| Source Set | Directory | Scope | Speed |
|---|---|---|---|
| **Unit** | `src/test/java/` | Single class, mocked deps | Fast |
| **Test Fixtures** | `src/testFixtures/java/` | Shared data, stubs, base classes | N/A |
| **Integration** | `src/integration-test/java/` | Spring context, DB, WireMock | Medium |
| **Business** | `src/business-test/java/` | Full E2E flows, real server | Slow |

A fifth **evaluation** suite scores answers against the approved test set using the real model. It lives only in Answering (`src/evaluation-test/java/`), runs as its own task in CI on every pull request except one that changes only documentation and the web app (`web/`), and never runs inside `./gradlew test`, `check` or `build`. See [15. Testing Model-Backed Code](#15-testing-model-backed-code).

The build logic itself is tested separately. The convention plugins in `build-logic/` (toolchain, Spotless, JaCoCo, test tiers, module rules) have Gradle TestKit **functional tests** in `build-logic/src/functionalTest/`. Each one runs a small fixture build and asserts that it passes or fails. They are not a fifth source set of the deployables. They run in `build-logic`'s `check`, and the root `check` includes that.

### Test Pyramid

```
         /\
        /  \       Business Tests
       /----\      Full server + WireMock + DB
      /      \
     / Integ  \    Integration Tests
    /----------\   Spring context + TestContainers + MockMvc
   /            \
  / Unit Tests   \ Unit Tests
 /----------------\ Pure Mockito, no Spring context
```

---

## 2. Test Naming Conventions

### Primary Convention: `should*` in camelCase

```java
void shouldRequeueQuestionWhenClarifyingQuestionReplied()
void shouldThrowIfQuestionNotFound()
void shouldReturnAllBindings()
void shouldMapVersionParsedEventToDomain()
```

**Rule:** All new tests use `should*` camelCase. No `given_When_Then` snake-cased names.

---

## 3. Test Structure: Given / When / Then

**Every test** follows the Given/When/Then pattern with explicit comment markers:

```java
@Test
void shouldHandleReplyEvent() {
    // given
    var question = NEEDS_CLARIFICATION_QUESTION;
    var event = SOME_REPLY_EVENT.toBuilder()
        .questionId(question.id())
        .build();
    given(questionRepository.findById(event.questionId()))
        .willReturn(Optional.of(question));
    var expected = question.requeueWith(event.assumption());

    // when
    handler.handle(event);

    // then
    then(questionRepository).should().save(eqIgnoringTimestamps(expected.question()));
    then(eventPublisher).should().publish(eqIgnoringTimestamps(expected.event()));
}
```

**For exception tests**, `// when` and `// then` are combined:

```java
@Test
void shouldThrowIfQuestionNotFound() {
    // given
    var event = SOME_REPLY_EVENT;
    given(questionRepository.findById(event.questionId()))
        .willReturn(Optional.empty());

    // when/then
    assertThatThrownBy(() -> handler.handle(event))
        .isInstanceOf(QuestionNotFoundException.class)
        .hasMessageContaining("Could not find question with id");
}
```

**Rules:**
- `// given` sets up inputs and expectations. Omit only if zero setup is needed.
- `// when` contains exactly one action (the method under test).
- `// then` contains only assertions or mock verifications.
- Use `var` for local variable declarations.

---

## 4. Mocking: BDD Mockito

### BDD Style (MANDATORY)

| BDD Style (REQUIRED) | Standard Style (FORBIDDEN) |
|---|---|
| `given(...).willReturn(...)` | `when(...).thenReturn(...)` |
| `then(...).should()` | `verify(...)` |
| `then(...).should(never())` | `verify(..., never())` |
| `then(...).shouldHaveNoInteractions()` | `verifyNoInteractions(...)` |

### Unit Test Setup

```java
@ExtendWith(MockitoExtension.class)
class ClarifyingQuestionReplyHandlerTest {
    @Mock private QuestionRepository questionRepository;
    @Mock private EventPublisher<StateChangedEvent> eventPublisher;
    @InjectMocks private ClarifyingQuestionReplyHandler handler;
}
```

### No Generic Argument Matchers (MANDATORY)

**Never use `any()`, `anyString()`, `anyLong()`, `eq()`, or similar generic matchers.** Always pass actual values.

```java
// FORBIDDEN: generic matchers
given(repo.findById(any())).willReturn(Optional.of(question));                // NEVER
given(repo.save(any(Question.class))).willAnswer(inv -> inv.getArgument(0)); // NEVER
then(repo).should().save(eq(expectedQuestion));                              // NEVER

// REQUIRED: actual values
given(repo.findById(questionId)).willReturn(Optional.of(question));         // CORRECT
then(repo).should().save(eqIgnoringTimestamps(expectedQuestion));           // CORRECT
```

**Allowed custom matchers** (these verify actual content, not bypass matching):
- `eqIgnoringTimestamps(expected)` — recursive comparison ignoring timestamp types
- `eqIgnoring(expected, "field1", "field2")` — recursive comparison ignoring specific fields

**Stubbing `save()` with return value:**
```java
given(repo.save(eqIgnoringTimestamps(expectedQuestion)))
        .willAnswer(inv -> inv.getArgument(0));
```

### `@Spy` for Real Mappers/Validators

```java
@Spy private final QuestionMapper mapper = Mappers.getMapper(QuestionMapper.class);
@Spy private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
```

MapStruct mappers and Jakarta validators are spied, so their real logic executes.

### Integration Test Mocking

```java
@MockitoBean private QuestionCommandHandler handler;
@MockitoSpyBean private SomeRealBean spiedBean;
```

### Handler Test Assertion Style (MANDATORY)

All handler/command handler unit tests use **interaction verification**, not return-value assertion:

```java
@Test
void shouldAddAssumption() {
    // given
    var question = QuestionFixtures.NEEDS_CLARIFICATION_QUESTION;
    given(questionRepository.findById(questionId))
        .willReturn(Optional.of(question));

    // Build expected: clone fixture, apply same domain operation
    var expectedResult = question.requeueWith(SOME_ASSUMPTION);
    given(questionRepository.save(eqIgnoringTimestamps(expectedResult.question())))
        .willAnswer(inv -> inv.getArgument(0));

    // when
    handler.addAssumption(questionId, SOME_ASSUMPTION);

    // then — verify interactions with expected objects
    then(questionRepository).should().save(eqIgnoringTimestamps(expectedResult.question()));
    then(eventPublisher).should().publish(eqIgnoringTimestamps(expectedResult.event()));
}
```

**Anti-patterns for handler tests:**
```java
// FORBIDDEN: assertThat on handler return value
var result = handler.addAssumption(questionId, SOME_ASSUMPTION);
assertThat(result.isQueued()).isTrue();                                    // FORBIDDEN

// FORBIDDEN: generic matchers in verifications
then(repo).should().save(any(Question.class));                             // FORBIDDEN
then(publisher).should().publish(any(StateChangedEvent.class));            // FORBIDDEN
```

---

## 5. Test Fixtures & Builders

### Fixture Location

All fixtures live in `src/testFixtures/java/`. **Never** define shared fixtures in `src/test/`.

### Fixture Structure

```
src/testFixtures/java/com/{org}/{domain}/{service}/test/
    FullContextIntegrationTest.java       # Integration test base
    RestControllerAbstractTest.java       # Controller test base
    TestUtils.java                        # Comparison utilities (MANDATORY)
    commons/
        AuthenticationGenerator.java      # Auth test helpers
    fixtures/
        {Aggregate}Fixtures.java          # One per aggregate (30+ constants per state)
        CommonFixtures.java               # Shared: SOME_AS_OF_DATE, SOME_PROFILE, etc.
        {Subdomain}Fixtures.java          # Per-subdomain fixtures
    stubs/
        {service}/{Service}Stubs.java     # One per external service
    request/
        Invalid{Request}Provider.java     # ArgumentsProvider for validation tests
```

### Fixture Design Patterns

**Pattern 1: Immutable static constants with descriptive names**
```java
@NoArgsConstructor(access = PRIVATE)
public final class QuestionFixtures {
    public static final Question NEW_QUESTION = createQuestionWithStatus(ASKED);
    public static final Question QUEUED_QUESTION = createQuestionWithStatus(QUEUED);
    public static final Question NEEDS_CLARIFICATION_QUESTION = createQuestionWithStatus(NEEDS_CLARIFICATION);
    public static final Question ANSWERED_QUESTION = createQuestionWithStatus(ANSWERED);
    // ... one constant per lifecycle state
}
```

**Pattern 2: Builder factory methods**
```java
public static QuestionRequestBuilder questionRequestBuilder() {
    return QuestionRequest.builder()
        .text("some-question-text")
        .asOfDate(SOME_AS_OF_DATE)
        .assumptions(assumptionsBuilder().build())
        .profileId(SOME_PROFILE_ID);
}
```

**Pattern 3: State-machine-based fixture generation**

`createQuestionWithStatus(Status)` walks the entity through its state machine from `ASKED` to the desired state, producing realistic test objects with proper state history.

**Pattern 4: `SOME_*` prefix convention**
```java
public static final LocalDate SOME_AS_OF_DATE = LocalDate.of(2026, 6, 30);
public static final Profile SOME_PROFILE = Profile.builder()...build();
```

**Pattern 5: Static import for clean test code**
```java
import static dev.stablecoin.agent.answering.test.fixtures.QuestionFixtures.NEW_QUESTION;
import static dev.stablecoin.agent.answering.test.fixtures.CommonFixtures.SOME_AS_OF_DATE;
```

**Pattern 6: `ArgumentsProvider` for parameterized tests**
```java
public static class QuestionWithMultipleStatesProvider implements ArgumentsProvider {
    @Override
    public Stream<? extends Arguments> provideArguments(ExtensionContext ctx) {
        return Stream.of(of(NEW_QUESTION), of(QUEUED_QUESTION), of(ANSWERED_QUESTION));
    }
}
```

### Fixture Rules

- One fixture class per aggregate/entity: `QuestionFixtures`, `VersionFixtures`, etc.
- Fixture classes are `public final` with a `private` constructor (utility class pattern)
- All factory methods are `public static` — callers use static imports
- Shared constants (e.g., `SOME_AS_OF_DATE`, `BASE_TIME`) also live in fixture classes
- Methods that depend on Spring beans (e.g., `saveEntity()`) stay in the test class — only pure factory methods go to testFixtures
- Both unit tests and integration tests use the same testFixtures

---

## 6. Assertions

### Library: AssertJ (exclusive)

No JUnit `assertEquals`/`assertTrue` anywhere. Only `assertThat` from AssertJ.

### Fluent Assertions

```java
assertThat(allBindings).containsOnly(destination1, destination2);
assertThat(shouldDiscardWhenInvalid).isFalse();
assertThat(result).isPresent().hasValue(expectedEntity);
assertThat(result).isEmpty();
```

### Recursive Comparison

```java
assertThat(result)
    .usingRecursiveComparison()
    .ignoringFields("generatedId", "createdAt")
    .isEqualTo(expected);

assertThat(apiError)
    .usingRecursiveComparison()
    .ignoringFields("details.documentLink")
    .ignoringCollectionOrder()
    .isEqualTo(expected);
```

### Exception Assertions

```java
assertThatThrownBy(() -> handler.handle(event))
    .isInstanceOf(QuestionNotFoundException.class)
    .hasMessageContaining("Could not find question with id");

assertThatThrownBy(() -> builder.withTransition(STATE1, STATE2, null))
    .isExactlyInstanceOf(IllegalStateException.class)
    .hasMessage("Cannot define the same transition twice for: STATE1 -> STATE2");
```

### Assertion Decision Tree

```
Is the result an object (entity, VO, DTO, event)?
  YES → Build expected object + single usingRecursiveComparison()
  NO  → Is it a primitive, boolean, enum, or Optional wrapper?
    YES → Single assertThat is acceptable
    NO  → Is it an exception?
      YES → assertThatThrownBy().isInstanceOf().hasMessage()
      NO  → Is it a collection?
        YES → assertThat(list).hasSize(n).containsOnly(...)
```

---

## 7. Parameterized Tests

```java
@ParameterizedTest
@ArgumentsSource(QuestionWithMultipleStatesProvider.class)
void shouldRejectQuestionInInvalidState(Question question) { ... }

@ParameterizedTest
@MethodSource("provideInvalidRequests")
void shouldRejectInvalidRequest(QuestionRequest request) { ... }

@ParameterizedTest
@CsvSource({"EU,EU", "US-NY,US", "US,"})
void shouldResolveParentJurisdiction(String code, String expectedParent) { ... }

@ParameterizedTest
@EnumSource(AuthorityLabel.class)
void shouldMapAllAuthorityLabels(AuthorityLabel label) { ... }
```

---

## 8. Test Base Class Hierarchy

### Design Decision: `@DynamicPropertySource` + Static Containers

We use the **static container + `@DynamicPropertySource`** pattern for Testcontainers, rather than custom test annotations (e.g. `@PgTest` / `@ServiceTest`) that hide container setup. Reasons:

- **No custom annotations needed** — standard Spring Test `@DynamicPropertySource` handles property injection
- **No `System.setProperty` side-effects** — properties are scoped to the test's `ApplicationContext`, not the JVM
- **Explicit container lifecycle** — static fields + `startAll()` makes the lifecycle visible in the base class
- **Proven with OrbStack/Docker Desktop** — avoids Docker API version compatibility issues that affect JUnit 5 extension-based approaches

### TestContainerSupport — Centralized Helper

Factory methods and lifecycle management for all Testcontainers. Each deployable has its own copy in `src/testFixtures/java/`, in its root package (`dev.stablecoin.agent.ingester` or `dev.stablecoin.agent.answering`). It uses the Testcontainers 2 API: `org.testcontainers.postgresql.PostgreSQLContainer` and `org.testcontainers.kafka.KafkaContainer`, which are not generic.

```java
@NoArgsConstructor(access = PRIVATE)
public final class TestContainerSupport {

    // The same images as the root compose.yaml; ComposeImagesTest fails the build when they drift.
    public static final String POSTGRES_IMAGE = "pgvector/pgvector:0.8.7-pg19";
    public static final String KAFKA_IMAGE = "apache/kafka:4.4.0";

    public static PostgreSQLContainer postgres(String databaseName) {
        var image = DockerImageName.parse(POSTGRES_IMAGE).asCompatibleSubstituteFor("postgres");
        return new PostgreSQLContainer(image)
                .withDatabaseName(databaseName)
                .withUsername("test")
                .withPassword("test");
    }

    // Topic auto-creation is off, as in the local runtime.
    public static KafkaContainer kafka() {
        return new KafkaContainer(DockerImageName.parse(KAFKA_IMAGE))
                .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
    }

    public static void startAll(Startable... containers) {
        // Starts each container; if one fails, stops those already started. Adds a shutdown hook.
    }

    public static void registerPostgresProperties(DynamicPropertyRegistry registry, PostgreSQLContainer postgres) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    public static void registerKafkaProperties(DynamicPropertyRegistry registry, KafkaContainer kafka) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }
}
```

**When adding new infrastructure**, add a factory + property registration method here following the same pattern. Don't use the plain `postgres` image: Flyway migrations that create the `vector` extension will fail on it. The test user is a superuser, so Answering's `CREATE EXTENSION IF NOT EXISTS vector` migration creates the extension here; in the local runtime the database setup has already installed it.

### Hierarchy Diagram

```
FullContextIntegrationTest (abstract, in testFixtures)
  │── @SpringBootTest(webEnvironment = RANDOM_PORT)
  │── @ActiveProfiles("test")
  │── static PostgreSQLContainer + @DynamicPropertySource
  │
  ├── RestControllerAbstractTest (abstract, Answering's testFixtures)
  │     │── @AutoConfigureMockMvc
  │     │── MockMvc, assertApiError(), readResponse()   (withRole() in E5)
  │     └── (Controller integration tests extend this)
  │
  └── BusinessTest (abstract, in testFixtures)                   [future]
        │── @Tag("business")
        │── WireMock + service client for API calls
        └── (Business flow tests extend this)
```

### FullContextIntegrationTest

The base class for all integration and business tests. Boots the full Spring context with Testcontainers PostgreSQL and a Testcontainers Kafka broker, both started once per JVM.

```java
@SuppressWarnings("resource")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class FullContextIntegrationTest {

    protected static final PostgreSQLContainer POSTGRES = postgres("{app}_test");
    protected static final KafkaContainer KAFKA = kafka();

    static {
        startAll(POSTGRES, KAFKA);
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry, POSTGRES);
        registerKafkaProperties(registry, KAFKA);
    }
}
```

The ingester's copy uses `DEFINED_PORT` instead of `RANDOM_PORT`. `RANDOM_PORT` sets `server.port=0`, which would replace the ingester's `server.port: -1` (no application port). Its test profile puts the management server on a free port, read with `@LocalManagementPort`. Health tests call actuator with a plain `RestClient` on the port from `@LocalServerPort` or `@LocalManagementPort` (both in `org.springframework.boot.test.web.server`).

**Key characteristics:**
- Container is started once per JVM via static initializer (reused across all test classes)
- `@DynamicPropertySource` injects container properties into each test's `ApplicationContext`
- Subclasses inherit the container and properties — no annotation stacking needed
- `@SuppressWarnings("resource")` suppresses unclosed-resource warnings on the container (JVM shutdown hook handles cleanup)

### RestControllerAbstractTest

Extends `FullContextIntegrationTest` and adds MockMvc support for controller tests. It lives in Answering's `testFixtures`, the only deployable with an API. `@AutoConfigureMockMvc` is in `org.springframework.boot.webmvc.test.autoconfigure` (artifact `spring-boot-starter-webmvc-test`), and responses are read with the context's Jackson 3 `JsonMapper`.

```java
@AutoConfigureMockMvc
public abstract class RestControllerAbstractTest extends FullContextIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    // The response status and an ApiError body with no field-level details.
    protected void assertApiError(MvcResult mvcResult, HttpStatus status, String code, String message) {
        assertApiError(mvcResult, status, code, message, null);
    }

    // The response status and an ApiError body whose details hold these field-level errors.
    protected void assertApiError(
            MvcResult mvcResult, HttpStatus status, String code, String message, Map<String, List<String>> errors) {
        var expected = new ErrorResponse(status.value(), ApiError.builder()
                .code(code)
                .status(status.getReasonPhrase())
                .message(message)
                .details(errors == null ? null : ApiError.Detail.builder().errors(errors).build())
                .build());
        var actual = new ErrorResponse(mvcResult.getResponse().getStatus(), readResponse(mvcResult, ApiError.class));
        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFields("body.details.documentLink")
                .ignoringCollectionOrder()
                .isEqualTo(expected);
    }

    @SneakyThrows
    protected <T> T readResponse(MvcResult mvcResult, Class<T> type) {
        return jsonMapper.readValue(mvcResult.getResponse().getContentAsByteArray(), type);
    }

    private record ErrorResponse(int httpStatus, ApiError body) {}
}
```

Status and body are compared as one object, so a test needs one `assertApiError` call. `withRole()` and `assertForbiddenApiError()` (403 with `SCA-ANS-0003`) arrive with Spring Security in E5.

A test that needs its own endpoints, such as `GlobalExceptionHandlerIT`, declares the controller as a static nested class and adds it with `@Import`. Boot's `TestTypeExcludeFilter` keeps classes nested in test classes out of component scanning, so no other test context gets those endpoints.

### BusinessTest

For full E2E tests that start the real server. Inherits all container infrastructure from `FullContextIntegrationTest`.

```java
@Tag("business")
@WireMockTest(httpPort = 4444)
@AutoConfigureMockMvc
public abstract class BusinessTest extends FullContextIntegrationTest {
    // Service client for making real HTTP calls
    // All external services stubbed via WireMock
}
```

### When to Use Which Annotation — Decision Tree

```
Is the code under test pure logic with no Spring dependencies?
├── YES → UNIT TEST (src/test/)
│   ├── Needs mocking? → @ExtendWith(MockitoExtension.class) + @Mock + @InjectMocks
│   ├── MapStruct mapper? → new MapperImpl() directly (no annotations needed)
│   └── Bean Validation? → Validator.validate() directly
│
└── NO → Does it need a running Spring context?
    ├── Testing a single component (controller, adapter, repository)?
    │   → INTEGRATION TEST (src/integration-test/)
    │   ├── Controller? → extend RestControllerAbstractTest + @MockitoBean services
    │   ├── JPA repository? → extend FullContextIntegrationTest + @Transactional
    │   ├── Retrieval query (pgvector / full-text)? → extend FullContextIntegrationTest + fixed fake embeddings
    │   ├── HTTP client? → extend FullContextIntegrationTest + @WireMockTest
    │   └── Flyway migration? → extend FullContextIntegrationTest (JdbcTemplate queries)
    │
    └── Testing a complete business flow across multiple components?
        → BUSINESS TEST (src/business-test/)
        └── extend BusinessTest + @WireMockTest
```

### Annotation Quick Reference

| Annotation | Test Type | Purpose |
|---|---|---|
| `@ExtendWith(MockitoExtension.class)` | Unit | Enables Mockito annotations without Spring |
| `@Mock` / `@InjectMocks` | Unit | Create mocks, inject into SUT |
| `@Spy` | Unit | Wrap real MapStruct mapper |
| `@SpringBootTest(RANDOM_PORT)` | Integration (via base class) | Boot full context |
| `@ActiveProfiles("test")` | Integration (via base class) | Activate test profile |
| `@DynamicPropertySource` | Integration (via base class) | Inject Testcontainers properties |
| `@AutoConfigureMockMvc` | Controller integration | Configure MockMvc |
| `@MockitoBean` | Integration | Replace Spring bean with mock |
| `@WireMockTest` | Client adapter + Business | HTTP mocking for external services |
| `@Transactional` | Repository integration | Auto-rollback after each test |
| `@Tag("business")` | Business (via base class) | Categorize as E2E test |
| `@Nested` | All levels | Group related test scenarios |
| `@ParameterizedTest` | All levels | Multiple input variations |

### What Is NOT Used (and Why)

| Not Used | Reason |
|---|---|
| `@DataJpaTest` | Removed in Spring Boot 4. All DB tests use full context via `FullContextIntegrationTest` — ensures Flyway, entity scanning, and the pgvector / full-text setup match production |
| `@WebMvcTest` | Controller tests use full context + `@MockitoBean` — ensures security filters, exception handlers, and content negotiation match production |
| H2 database | Testcontainers PostgreSQL ensures SQL dialect compatibility (function indexes, `TIMESTAMPTZ`, `NUMERIC` precision, `vector` columns, `tsvector` full-text). No "works on H2, breaks on Postgres" |
| Mocked database / mocked vector store in integration tests | Retrieval correctness depends on real pgvector and full-text behavior; integration tests always hit real Postgres |
| `@ServiceConnection` | `@DynamicPropertySource` gives explicit control over which properties are set and works consistently across Testcontainers versions |
| Custom `@PgTest`/`@ServiceTest` annotations | Evaluated from the foundation library pattern but adds indirection without benefit — `@DynamicPropertySource` on the base class is simpler and Spring-native |
| `@DirtiesContext` on integration tests | Only use on business tests if needed. Integration tests share context for speed |
| `@Sql` scripts | Test data created programmatically via fixtures + repository save |
| `when/thenReturn/verify` | BDDMockito (`given/willReturn/then/should`) used exclusively |
| JUnit assertions | AssertJ used exclusively |

### Which Base Class to Extend

| Test Type | Base Class | Annotations on Test |
|---|---|---|
| Flyway migration tests | `FullContextIntegrationTest` | (inherited) |
| JPA repository tests | `FullContextIntegrationTest` | `@Transactional` on test |
| Retrieval query tests | `FullContextIntegrationTest` | (inherited) + fixed fake embeddings |
| Controller HTTP tests | `RestControllerAbstractTest` | `@MockitoBean` on services |
| HTTP client adapter tests | `FullContextIntegrationTest` | `@WireMockTest` |
| Full lifecycle E2E | `BusinessTest` | `@WireMockTest` |
| Unit tests | None | `@ExtendWith(MockitoExtension.class)` |
| Mapper unit tests | None | Plain JUnit |

### application-test.yml — Test Profile Configuration

The `test` profile (`src/testFixtures/resources/application-test.yml`, so the integration and business tiers both get it) overrides the main config for test infrastructure:

```yaml
spring:
  datasource:
    hikari:
      # Many cached contexts share one PostgreSQL container; keep each pool small.
      maximum-pool-size: 4
      minimum-idle: 1
  jpa:
    hibernate:
      ddl-auto: validate           # Validate schema matches Flyway migrations (once JPA arrives)
  # Dummy values for external service config (fail-fast in prod, safe defaults in test).
  # The model is never called from unit/integration tests: the model ports are
  # replaced with @MockitoBean, so this key only has to satisfy startup.
  ai:
    anthropic:
      api-key: test-api-key
```

Flyway runs through Spring Boot's auto-configuration in every profile, so the test profile doesn't enable it. The `jpa` and `ai` keys join when JPA and Spring AI do. The ingester's profile also sets `management.server.port: 0`.

### Summary Table

| Aspect | Unit Tests | Integration Tests | Business Tests |
|---|---|---|---|
| **Base Class** | None | `FullContextIntegrationTest` | `BusinessTest` |
| **Annotations** | `@Test`, `@Nested` | `@SpringBootTest`, `@ActiveProfiles` | `@Tag("business")` |
| **Testcontainers** | None | Postgres (pgvector) and Kafka, both from `FullContextIntegrationTest` | Postgres (pgvector) and Kafka |
| **Profile** | default | `test` | `test` |
| **MockMvc** | No | Yes | Yes |
| **Mocking** | Mockito | Selective mocks | Minimal (real beans) |
| **Database** | None | Real PostgreSQL | Real PostgreSQL |
| **Use Case** | Model logic | Layer integration | Full lifecycle |
| **Examples** | `DomainModelTest` | `FlywayMigrationIntegrationTest` | `ProvisioningLifecycleTest` |

---

## 9. Business Test Setup

Full E2E tests that start the real server and verify complete lifecycle flows.

```java
class QuestionFlowBusinessTest extends BusinessTest {

    @BeforeEach
    void setUp() {
        // Set up all WireMock stubs for external services
    }

    @Test
    void shouldCompleteFullQuestionFlow() {
        // Ask a Question via API
        // Trigger state transitions via events
        // Verify state transitions through the entire lifecycle
        // Assert final state
    }
}
```

**Supporting infrastructure:**
- `TestContext` — builder-based test context holding all accumulated state
- `BusinessTestHelper` — static helper methods for common setup
- `BusinessTestMapper` — MapStruct mapper for test assertions

---

## 10. Architecture Test (MANDATORY)

Every deployable has ArchUnit architecture tests in `src/test`, run by `check`. They are the first tests written for a new deployable.

### The Rules

Each deployable has an `ArchitectureRules` class that builds every rule from a base package, so the same rule runs against the production classes and against test fixtures.

| Rule | Fails when |
|------|------------|
| Layer membership | a class sits outside `domain`, `application` and `infrastructure`, other than the `@SpringBootApplication` class |
| Dependency direction | the domain depends on application or infrastructure, or application and infrastructure depend on each other |
| Domain Spring allowlist | the domain depends on Spring outside `stereotype`, `transaction` and `data.domain` |
| Domain without JPA | the domain depends on `jakarta.persistence` |
| Package-private adapters | a public infrastructure class implements a domain interface, directly or through a superclass |
| No controllers (ingester only) | a class is a `@Controller`, a `@RestController` or a controller advice |

```java
final class ArchitectureRules {

    static ArchRule layersPointToTheDomain(String base) {
        return layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .withOptionalLayers(true)
                .layer("APPLICATION").definedBy(base + ".application..")
                .layer("DOMAIN").definedBy(base + ".domain..")
                .layer("INFRASTRUCTURE").definedBy(base + ".infrastructure..")
                .whereLayer("APPLICATION").mayOnlyAccessLayers("DOMAIN")
                .whereLayer("INFRASTRUCTURE").mayOnlyAccessLayers("DOMAIN")
                .whereLayer("DOMAIN").mayNotAccessAnyLayer();
    }

    static ArchRule domainUsesOnlyAllowedSpring(String base) {
        return noClasses().that().resideInAPackage(base + ".domain..")
                .should().dependOnClassesThat(resideInAPackage("org.springframework..")
                        .and(resideOutsideOfPackages(
                                "org.springframework.stereotype..",
                                "org.springframework.transaction..",
                                "org.springframework.data.domain..")))
                .allowEmptyShould(true);
    }

    // ... one static method per rule in the table
}
```

**Why allow `@Transactional` in domain?** Domain command handlers own transaction boundaries. This keeps business orchestration in the domain layer and controllers as thin DTO-mapping shells. **Why `data.domain`?** Query ports take and return `Pageable`, `Sort` and `Page`.

### Real Code and Negative Tests

- `{Deployable}ArchitectureTest` runs every rule on the production classes, imported from the module's jar or class directory by `ArchitectureRules.productionClasses()`, which `{Deployable}RootPackageTest` uses too. With `java-test-fixtures`, the main classes reach the test classpath as a jar, so import it with `importJar`. The root-package rule is in `ArchitectureRules` as well, so both tests use one definition.
- `{Deployable}ArchitectureRulesTest` runs every rule against test-only fixture classes under `<root>.archfixture.<case>`, with that package as the base, and asserts that the failure report names the fixture class. Fixtures that must pass (for example, a domain class with `@Service` and `@Transactional`) assert that there is no violation. A rule that stops matching its fixture fails its test.
- Don't use `@AnalyzeClasses`. It imports the test classpath, so the fixtures would break the check on the real code.

### Rules That Match Nothing Yet

A rule that can match no classes yet (no adapters exist) calls `.allowEmptyShould(true)` itself. The layered rule uses `withOptionalLayers(true)` instead. There is no project-wide `archRule.failOnEmptyShould=false`, so every other rule, including the root-package rule, stays strict.

---

## 11. TestUtils (MANDATORY)

Every service must have `TestUtils` in `src/testFixtures/java/`. This provides timestamp-agnostic comparison utilities.

### Required Gradle Dependencies for testFixtures

```kotlin
testFixturesImplementation("org.assertj:assertj-core")
testFixturesImplementation("org.mockito:mockito-core")
```

### Full Implementation

```java
@Slf4j
public final class TestUtils {

    private TestUtils() {}

    public static <T> T eqIgnoringTimestamps(T expected) {
        return eqIgnoring(expected);
    }

    public static <T> T eqIgnoring(T expected, String... fieldsToIgnore) {
        return argThat(it -> isEqualIgnoringTimestampsAnd(it, expected, fieldsToIgnore));
    }

    private static <T> boolean isEqualIgnoringTimestampsAnd(
            T original, T expected, String... fieldsToIgnore) {
        try {
            assertThat(original)
                    .usingRecursiveComparison()
                    .ignoringFieldsOfTypes(
                        ZonedDateTime.class,
                        LocalDateTime.class,
                        LocalDate.class,
                        Instant.class)
                    .ignoringFields(fieldsToIgnore)
                    .isEqualTo(expected);
            return true;
        } catch (Throwable t) {
            log.error("Comparison failed: {}", t.toString());
            return false;
        }
    }
}
```

### Usage

| Method | When to Use |
|---|---|
| `eqIgnoringTimestamps(expected)` | Saved/published objects where only timestamps differ |
| `eqIgnoring(expected, "eventId", "correlationId")` | Events with random IDs generated inside the handler |
| `eqIgnoring(expected, "entityId")` | New entities created with `UUID.randomUUID()` inside handler |

### Usage in Tests

```java
// In mock verification
then(questionRepository).should().save(eqIgnoringTimestamps(expectedQuestion));
then(eventPublisher).should().publish(eqIgnoring(expectedEvent, "eventId", "correlationId"));

// In mock stubbing
given(repo.save(eqIgnoringTimestamps(expectedQuestion)))
        .willAnswer(inv -> inv.getArgument(0));
```

---

## 12. Test Data Isolation

| Strategy | Where Used | Trade-off |
|---|---|---|
| `@Transactional` rollback | Integration tests (JPA) | Fast — auto-rollback. But tests don't see committed state. |
| `@DirtiesContext` | Business tests | Slow — context rebuilt. Guarantees full isolation. |
| WireMock reset | Integration + business | `@BeforeEach` resets stubs to prevent cross-test contamination. |

**When to use which:**
- **Unit tests**: No isolation concerns — pure mocks, no shared state
- **Integration tests**: `@Transactional` on JPA tests for auto-rollback. `@MockitoBean`/`@MockitoSpyBean` for service isolation.
- **Business tests**: `@DirtiesContext` because they use a real server with real DB writes

**Rule:** Prefer `@Transactional` rollback for speed. Reserve `@DirtiesContext` for full E2E tests only.

---

## 13. Coverage & Quality Gates

Configure Jacoco:
- Line coverage >= 80%
- Branch coverage >= 70%
- Enforce via CI pipeline
- Exclude generated code (MapStruct mappers, Lombok builders)

---

## 14. Anti-Patterns Summary

| FORBIDDEN | REQUIRED |
|---|---|
| Multiple `assertThat` on individual fields of a result object | Build expected object + single `usingRecursiveComparison()` |
| Asserting only 2-3 fields out of 10 | Recursive comparison catches ALL field changes |
| `when().thenReturn()` | `given().willReturn()` |
| `verify()` | `then().should()` |
| `any()`, `anyString()`, `eq()` | Actual values or `eqIgnoringTimestamps`/`eqIgnoring` |
| JUnit `assertEquals`/`assertTrue` | AssertJ `assertThat()` |
| `assertThat` on handler return values | `then().should().save(expected)` interaction verification |
| `@SpringBootTest` directly on test class | Extend provided base test classes |
| Fixtures as private methods in test classes | Fixture classes in `src/testFixtures/` |
| `any(Entity.class)` in save verifications | `eqIgnoringTimestamps(expected)` or `eqIgnoring(expected, ...)` |
| `@Autowired` in test classes | Constructor injection or `@Mock`/`@InjectMocks` |
| Missing `// given / when / then` markers | Always include section markers |
| Mixing interaction verification with return-value assertions | Pick one: interaction (handlers) or return-value (mappers, queries) |
| Calling the real model from unit or integration tests | Stub the model port (`given(...)` / `@MockitoBean`) |
| Mocking the database or vector store in integration tests | Real Postgres + pgvector via Testcontainers |

---

## 15. Testing Model-Backed Code

The model is the only non-deterministic part of the system. Project [ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md) keeps everything around it as our own explicit code, so that code gets ordinary, deterministic tests. All the house rules above still apply.

### Never call the real model from unit or integration tests

The model sits behind domain ports (e.g. `AnswerModelPort`, `EmbeddingPort`); the Spring AI adapter is the only class that touches the model.

- **Unit tests:** `@Mock` the port and stub it with BDD Mockito using actual values: `given(answerModel.draft(SOME_PROMPT)).willReturn(SOME_DRAFT)`. No `any()`.
- **Integration tests:** replace the port with `@MockitoBean`.
- The Spring AI adapter itself is tested against WireMock (`@WireMockTest`), never against the live API.

### Unit-test the deterministic pipeline steps

These steps are our own code and decide whether the quality bar is met, so each one needs ordinary unit tests with `SOME_*` fixtures and the golden rule:

| Step | Examples of what to cover |
|---|---|
| Per-jurisdiction retrieval | Each jurisdiction retrieved separately; no cross-jurisdiction leakage |
| As-of-date filtering | Not-yet-effective, superseded and contingent versions excluded or included correctly |
| Authority filtering | Drafts never reach the law section; labels carried through |
| Sentence-by-sentence claim checking | Failing sentence triggers regeneration; drop only after the fixed number of attempts, with a notice |
| Gap handling | No supporting provision leads to an admitted gap, not an answer |
| Cross-reference following | Referenced provisions resolved at the right version; cycles and depth limits |

### Retrieval integration tests use real Postgres + pgvector

Hybrid retrieval ([ADR 0008](../adr/0008-hybrid-retrieval-in-postgres.md)) is tested against the `pgvector/pgvector` Testcontainer via `FullContextIntegrationTest`. **Never mock the database.** Seed provisions with **fixed fake embeddings** (hand-built vectors in `testFixtures`, e.g. `SOME_EMBEDDING`), so results and ranking are reproducible and `EmbeddingPort` is stubbed, not called.

### Quality-bar scoring is a separate evaluation suite

Scoring against the approved test set (PRD section 8: 100% supported claims, 100% gaps admitted, ≥ 90% correct, plus the as-of-date and draft checks) calls the real model and costs money. So:

- It is **not** part of `./gradlew test`, `check` or `build`, so local builds stay free and offline.
- It is a separate task, `./gradlew evaluationTest`. It needs a real API key once the Test set has Approved answers (E6). Until then the suite has no tests, so it runs and passes with no key.
- PRD §8.1 requires it to "run automatically on every change to the system", so CI runs it as a **merge gate on every pull request**, with the key as a CI secret: a pull request cannot merge unless the quality bar (PRD §8.2) is met. It does not run on every push (decided by the owner, 2026-11-28), and a pull request that changes only documentation skips it, because it cannot change an Answer (decided by the owner, 2026-11-29). So does one that changes only documentation and the web app in `web/` (decided by the owner, 2026-11-29, #51).
- It is never restored from the build cache or treated as up to date: it scores with the real model, which is no Gradle input, so it runs every time it is asked for.
- It lives in a separate `src/evaluation-test/java/` source set with its own `evaluationTest` Gradle task, and its tests are tagged `@Tag("evaluation")`. `test`, `check` and `build` never include it.

---

## Quick Reference: Test Cheat Sheet

| What to Test | Test Type | Annotation | Base Class |
|---|---|---|---|
| Domain logic, handlers, services | Unit | `@ExtendWith(MockitoExtension.class)` | None |
| MapStruct mappers | Unit | None (plain JUnit) | None |
| Controller HTTP behavior | Integration | (inherited from base) | `RestControllerAbstractTest` |
| JPA repository queries | Integration | `@Transactional` | `FullContextIntegrationTest` |
| Retrieval queries (pgvector / full-text) | Integration | (inherited from base) | `FullContextIntegrationTest` |
| Model-backed pipeline steps | Unit | `@ExtendWith(MockitoExtension.class)` | None |
| Quality-bar scoring (real model) | Evaluation (CI, separate task) | `@Tag("evaluation")` | None decided |
| Architecture layer rules | Unit | None (plain JUnit, rules from `ArchitectureRules`, §10) | None |
| Full lifecycle flows | Business | (inherited from base) | `BusinessTest` |

### `@Nested` Test Classes

Use JUnit 5 `@Nested` to group tests by scenario:

```java
class ClarifyingQuestionReplyHandlerTest {

    @Nested
    class WhenEventIsValid {
        @Test void shouldProcessEvent() { ... }
        @Test void shouldPublishStateChange() { ... }
    }

    @Nested
    class WhenQuestionNotFound {
        @Test void shouldThrowException() { ... }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class LoggingTests {
        @Test void shouldLogWarning(CapturedOutput output) { ... }
    }
}
```

**Conventions:**
- Inner class names: `WhenEventIsValid`, `WhenQuestionNotFound`, `LoggingTests`
- Each `@Nested` class can have its own `@BeforeEach`
- Avoid nesting more than one level deep

### Log Capture

```java
@Nested
@ExtendWith(OutputCaptureExtension.class)
class LoggingTests {
    @Test
    void shouldLogWarning(CapturedOutput output) {
        // ... trigger action ...
        assertThat(output).contains("expected log message");
    }
}
```
