# Customer Service

A Java 17 customer microservice using Spring Boot 4.2.1, Spring Data JPA, PostgreSQL, Flyway, Log4j2, and Springdoc OpenAPI 3.1.

## Architecture

```text
com.example.customer
├── CustomerApplication.java
├── config/       OpenAPI metadata and shared configuration
├── controller/   REST endpoints
├── dto/          Immutable request/response records
├── entity/       JPA customer entity and status
├── exception/    API error types and centralized exception mapping
├── filter/       Correlation ID filter and MDC lifecycle
├── logging/      Log/MDC key constants
├── repository/   Spring Data JPA persistence
├── service/      Registration and merchant lookup operations
└── util/         Server-side UUID generation
```

The request flow is:

```text
HTTP request → CorrelationIdFilter → CustomerController → CustomerServiceImpl
→ CustomerRepository → PostgreSQL → CustomerResponse → HTTP response
```

The filter validates or generates `X-Correlation-ID`, places it in Log4j2 `ThreadContext`, and returns it in the response header. Spring validation checks the request DTO before it reaches the controller. The service normalizes the email, checks for duplicates, generates the customer UUID, saves the customer in a transaction, and maps the saved entity to a DTO.

## API

### Register a customer

`POST /api/v1/customers` returns `201 Created`.

> **Current API contract:** The request requires a `merchantId` UUID in addition to the three fields in the initial customer-registration example. This service also currently returns the full customer details and supports merchant lookup. Requests without `merchantId` receive `400 Bad Request`.

```bash
curl -i http://localhost:8080/api/v1/customers \
  -H 'Content-Type: application/json' \
  -H 'X-Correlation-ID: 550e8400-e29b-41d4-a716-446655440001' \
  -d '{
    "customerName": "Mahesh",
    "email": "mahesh@example.com",
    "phoneNumber": "9876543210",
    "merchantId": "550e8400-e29b-41d4-a716-446655440000"
  }'
```

Example response (UUID and timestamps are generated at runtime):

```json
{
  "customerId": "550e8400-e29b-41d4-a716-446655440002",
  "customerName": "Mahesh",
  "email": "mahesh@example.com",
  "phoneNumber": "9876543210",
  "merchantId": "550e8400-e29b-41d4-a716-446655440000",
  "status": "ACTIVE",
  "createdAt": "2026-12-24T10:30:00",
  "updatedAt": "2026-12-24T10:30:00"
}
```

The client cannot set `customerId` or `status`; the service assigns a random UUID and defaults status to `ACTIVE`. Email is required, must be valid, and must be unique. Phone numbers must contain 8–15 digits, optionally prefixed by `+`.

### Validation error

```bash
curl -i http://localhost:8080/api/v1/customers \
  -H 'Content-Type: application/json' \
  -d '{
    "customerName": " ",
    "email": "not-an-email",
    "phoneNumber": "12",
    "merchantId": "550e8400-e29b-41d4-a716-446655440000"
  }'
```

Returns `400 Bad Request` with a standard error body:

```json
{
  "timestamp": "2026-12-24T10:30:00Z",
  "status": 400,
  "error": "BAD_REQUEST",
  "message": "customerName: Customer name is required; email: Email must be a valid email address; phoneNumber: Phone number must contain 8 to 15 digits and may start with +",
  "path": "/api/v1/customers",
  "correlationId": "550e8400-e29b-41d4-a716-446655440001"
}
```

Error messages may contain multiple validation failures and are sorted; timestamps and generated IDs vary.

### Duplicate email

Repeat the successful registration using the same email:

```bash
curl -i http://localhost:8080/api/v1/customers \
  -H 'Content-Type: application/json' \
  -d '{
    "customerName": "Mahesh",
    "email": "mahesh@example.com",
    "phoneNumber": "9876543210",
    "merchantId": "550e8400-e29b-41d4-a716-446655440000"
  }'
```

Returns `409 Conflict` with `error: "CONFLICT"` and a duplicate-email message.

### List customers for a merchant

`GET /api/v1/customers?merchantId=<uuid>` returns the merchant's customers in creation order. A merchant with no customers receives `200 OK` and an empty array. A missing or invalid UUID returns `400 Bad Request`.

```bash
curl -i 'http://localhost:8080/api/v1/customers?merchantId=550e8400-e29b-41d4-a716-446655440000'
```

### Correlation ID

Omit the header to have the service generate a UUID and return it as `X-Correlation-ID`:

```bash
curl -i http://localhost:8080/api/v1/customers \
  -H 'Content-Type: application/json' \
  -d '{"customerName":"Mahesh","email":"mahesh@example.com","phoneNumber":"9876543210","merchantId":"550e8400-e29b-41d4-a716-446655440000"}'
```

To supply a correlation ID, include a UUID in the header:

```bash
-H 'X-Correlation-ID: 550e8400-e29b-41d4-a716-446655440001'
```

The filter accepts UUID-form correlation IDs. Missing or invalid values are replaced with a generated UUID. The correlation ID is included in JSON error responses and JSON logs. MDC is thread-local and is cleared in a `finally` block. For `CompletableFuture` or other executor-based work, capture and explicitly restore the required context in the task (or use a context-propagating executor); MDC is not automatically propagated between threads.

## Errors

`GlobalExceptionHandler` returns a consistent error response containing `timestamp`, `status`, `error`, `message`, `path`, and `correlationId`.

| Situation | HTTP status |
|---|---:|
| Request validation, malformed JSON, missing/invalid merchant ID | 400 |
| Customer not found | 404 |
| Duplicate email or database constraint conflict | 409 |
| Unexpected server failure | 500 |

Internal exception details are logged server-side and are not returned to API consumers.

## Retry, circuit breaker, and fallback

Resilience4j 2.4.0 protects customer registration and merchant lookup from transient PostgreSQL/data-access failures:

- Retry makes up to 3 attempts, starting at 250 ms and doubling the wait between attempts. Only transient or database-resource failures are retried; integrity/duplicate conflicts are not.
- The `customerDatabase` circuit breaker uses a 10-call window, requires at least 5 calls, and opens at a 50% failure rate. It remains open for 30 seconds, then allows up to 3 half-open calls to check recovery.
- The circuit breaker wraps the retry so it records the final outcome of a request rather than each retry attempt. Transaction advice runs within each attempt.
- When retries are exhausted or the circuit is open, the fallback throws a service-unavailable exception. The API returns a standard `503 Service Unavailable` error with the request's correlation ID. It does not report a successful registration or an empty lookup result.

Thresholds and timings are configured under `resilience4j` in `application.yml`.

## Persistence and migrations

PostgreSQL stores UUID identifiers using the native `UUID` type. `spring.jpa.hibernate.ddl-auto=validate` prevents Hibernate from generating production schema; Flyway migrations run at startup.

- `V1__create_customer_table.sql` creates the customer table, email uniqueness constraint, status check, primary key, and name index.
- `V2__add_merchant_id_to_customers.sql` adds the merchant UUID and lookup index.

**Migration note:** V2 currently adds `merchant_id` as nullable. Existing rows are not assigned to a merchant automatically, as that mapping is domain-specific. Before enforcing `NOT NULL` in a future migration, backfill existing rows with the correct merchant IDs; never edit an already-applied migration. Add changes as new versioned scripts such as `V3__description.sql`.

## Configuration and profiles

`application.yml` defaults to the `local` profile and configures JPA validation, Flyway, server port, and OpenAPI. For local database settings, use Spring's environment overrides `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`; do not put real credentials in source control.

SIT, QA, and UAT require `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` from the environment/secret manager. The API documentation is enabled locally and disabled by default in those profiles. Set `SERVER_PORT` to override port 8080. Set `API_DOCS_ENABLED` and `SWAGGER_UI_ENABLED` to control documentation availability.

Example local PostgreSQL instance:

```bash
docker run --name customer-postgres \
  -e POSTGRES_DB=customerdb \
  -e POSTGRES_USER=customer_user \
  -e POSTGRES_PASSWORD=your-local-password \
  -p 5432:5432 -d postgres:16
```

Set connection variables and run with Maven:

```bash
export DB_URL=jdbc:postgresql://localhost:5432/customerdb
export DB_USERNAME=customer_user
export DB_PASSWORD='your-local-password'
export SPRING_DATASOURCE_URL="$DB_URL"
export SPRING_DATASOURCE_USERNAME="$DB_USERNAME"
export SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD"
mvn spring-boot:run
```

Run the packaged jar with each profile:

```bash
java -jar target/customer-service.jar --spring.profiles.active=local
java -jar target/customer-service.jar --spring.profiles.active=sit
java -jar target/customer-service.jar --spring.profiles.active=qa
java -jar target/customer-service.jar --spring.profiles.active=uat
```

## Logging

Log4j2 is used without Logback. The local profile uses colorized console output; SIT, QA, and UAT use JSON console output with UTC timestamp, severity, application name, environment, logger, thread, message, correlation ID, and trace ID when present. Exception stack traces are recorded in logs but are not exposed in API error responses.

Use `LOG_LEVEL` for the root level, `CUSTOMER_LOG_LEVEL` for this service's package, and `SPRING_LOG_LEVEL` for Spring logs. Supported levels include `DEBUG`, `INFO`, `WARN`, and `ERROR`. Avoid logging passwords, tokens, and customer PII; current service logs do not include request payloads or contact details.

## OpenAPI and Swagger UI

Springdoc serves OpenAPI 3.1 documentation at `/v3/api-docs` and Swagger UI at `/swagger-ui/index.html` when enabled. The API title, description, endpoint operations, request/response DTOs, and documented status codes (including 503 for unavailable persistence) are included in the generated specification.

## Tests and build

The project uses JUnit 5, Mockito, MockMvc, Spring Boot Test, and Testcontainers PostgreSQL.

```bash
mvn test
mvn package
```

Controller, service, exception, and correlation-filter tests run without an external database. Repository integration tests use Testcontainers and are skipped when Docker is unavailable. A real application startup/migration also requires a reachable PostgreSQL instance and configured database credentials.

## Requirement check

- Implemented: Java 17/Spring Boot, layered API, DTO validation, UUID generation, PostgreSQL/Flyway, profile configuration, Log4j2 JSON with MDC correlation IDs, retry/circuit-breaker handling with 503 fallback, centralized errors, Springdoc, unit/controller tests, and PostgreSQL Testcontainers tests.
- Current API differs from the initial three-field example: `merchantId` is mandatory, the response contains additional customer fields, and merchant lookup is available.
- Repository tests cannot be exercised in environments without Docker; application migration/startup requires PostgreSQL.
- V2 leaves `merchant_id` nullable for existing rows; a future non-null constraint requires a domain-approved backfill.
