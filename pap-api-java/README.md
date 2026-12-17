# PAP API (Java)

Spring Boot implementation of the PAP (Policy Administration Point) back end for the React UI
([`pap-ui-react`](../pap-ui-react)). Policies are XACML 3.0 `Policy` and `PolicySet` documents. They are
validated, converted to and from XML and evaluated with the engine in [`xacml-core-java`](../xacml-core-java),
the same engine the PDP ([`pdp-api-java`](../pdp-api-java)) uses.

## Requirements

- JDK 21+
- Maven is optional: the bundled wrapper (`mvnw` / `mvnw.cmd`) downloads it on first use

## Running

```bash
./mvnw spring-boot:run            # Windows: mvnw.cmd spring-boot:run
```

The API listens on **http://localhost:5200**, the UI's default `VITE_API_URL`. On first start it seeds the
system roles, a default domain and an `admin` / `admin123` account. Change that password before any shared use.

- Swagger UI: http://localhost:5200/swagger
- OpenAPI document: http://localhost:5200/swagger/v1/swagger.json

Build and test:

```bash
./mvnw verify                     # compiles, runs the engine, unit and integration tests, builds target/pap-api-java-1.0.0.jar
java -jar target/pap-api-java-1.0.0.jar
```

The build adds `../xacml-core-java/src/main/java` and its tests as source folders, so the engine has no build
of its own.

## Configuration

Settings live in `src/main/resources/application.yml` and can be overridden with environment variables or
`--property=value` arguments.

| Property | Environment variable | Default |
| --- | --- | --- |
| `server.port` | `PORT` | `5200` |
| `pap.jwt.secret` | `PAP_JWT_SECRET` | development key; **set a real secret in production** |
| `pap.jwt.access-token-expiry-hours` | | `2` |
| `pap.jwt.refresh-token-expiry-days` | | `7` |
| `pap.data-store.folder` | `PAP_DATA_FOLDER` | `data` (relative to the working directory) |
| `pap.cors.allowed-origin-patterns` | | `http://localhost:5173`, `https://app-pap-ui-*.azurewebsites.net` |

## API

All endpoints except sign-in (`/api/auth` login, OTP and refresh) need a Bearer token, and they work in the current user's domain.
Enum values are PascalCase (`"Policy"`, `"PolicySet"`, `"Permit"`, `"ConditionGroup"`). Nulls are omitted.
Timestamps are ISO-8601 UTC. Errors are RFC 7807 problem responses with `title` and, for field errors,
`errors` (for example `{"errors": {"Request.Name": ["'Request Name' must not be empty."]}}`).

### Policies and policy sets

| Route | |
| --- | --- |
| `GET /api/policies?page&pageSize&search` | List (paged) |
| `GET /api/policies/{id}` | One document: `{id, name, description, document: {kind, policy \| policySet}, ...}` |
| `POST /api/policies`, `PUT /api/policies/{id}` | Save `{name, description, document}` |
| `DELETE /api/policies/{id}` | Refused (409) while a policy set refers to the last version of this document |
| `POST /api/policies/import` | `{content, name?, replace}`: XACML 3.0 XML or this API's JSON export |
| `GET /api/policies/{id}/export/{xml\|json\|md}` | XACML 3.0 XML, JSON, or a plain-language Markdown description |

- A document must be valid XACML 3.0. Otherwise the response is `400` with title
  `The policy is not valid XACML 3.0.` and an `issues` list of `{isError, location, message}`.
- The XACML id and version identify a document. A second document of the same kind with the same id and
  version is refused with `409`, and so is an import of one unless `replace` is set.
- An import reports `warnings`, for example for shared items that are not in this library; those are written
  inline. XML that cannot be read gives `400` with title `The file could not be read as XACML 3.0.`.

### Shared Library

| Route | Content |
| --- | --- |
| `/api/shared-rules` | `{name, description, category, rule}`; the rule id becomes the library id |
| `/api/shared-targets` | `{name, description, category, target}` |
| `/api/shared-components?kind=` | `{kind, name, description, attribute \| value \| match \| conditionGroup}` |

Each supports `GET` (list), `GET /{id}`, `POST`, `PUT /{id}` and `DELETE /{id}`. Every item lists the policies
that use it in `usedByPolicies`. An item still in use cannot be deleted (`409`). Components have the kinds
`Attribute`, `Value`, `Match` and `ConditionGroup`. A component may use components of the kinds below its own
(a match uses attributes and values, a condition group uses matches, attributes and values). A component kind
cannot be changed.

### XACML tools

| Route | |
| --- | --- |
| `GET /api/xacml/catalog` | Data types, categories, combining algorithms, functions and common attribute ids, for editors |
| `POST /api/xacml/validate` | `{document}` → issues |
| `POST /api/xacml/xml` | `{document \| rule \| target \| component}` → `{xml}`, a draft's XACML XML |
| `POST /api/xacml/parse` | `{content}` (XML) → `{document, warnings}` |

### Test cases, roles and the rest

- `POST /api/test-cases/{id}/run` evaluates the case's input against its policy, or against the domain's
  top-level documents (those no other document refers to, combined with deny-overrides). The input may be simple
  JSON (`{"subject": {...}, "resource": {...}, "action": {...}, "environment": {...}}`, matched leniently), the
  XACML JSON Profile or XACML XML. The result has `decision`, `matchedPolicies`, `statusCode`,
  `statusMessage`, `obligations`, `advice`, `requestFormat` and `responseXml` (the XACML `<Response>`).
- Custom roles carry `permissions` (`manage_users`, `manage_domains`, `manage_roles`, `manage_policies`,
  `test_policies`, `manage_scenarios`).
- `/api/auth`, `/api/users`, `/api/domains`, `/api/scenarios` and `/api/settings` manage sign-in and the PAP itself.

## Data files

The data folder holds one JSON file per entity: `domains.json`, `users.json`, `roles.json`, `refresh-tokens.json`,
`settings.json`, `policies.json`, `shared-rules.json`, `shared-targets.json`, `shared-components.json`,
`scenarios.json` and `test-cases.json`. Writes are atomic (temp file + move) and serialized per file. The PDP
reads the policy and Shared Library files directly.

Policies and shared rules stored in the earlier, pre-XACML format (a `policyDefinition` with rules, targets and
conditions) are converted to XACML 3.0 when read and saved in the new format the next time their file is written.

## Project layout

```
src/main/java/com/pap
├── config/        Spring configuration: security, CORS, Jackson, OpenAPI, typed properties
├── domain/model/  entities: policies, the Shared Library, test cases, users, roles, ...
├── json/          Jackson support shared by the API and the data files
├── repository/    JSON file persistence with domain scoping and upgrade of old data
├── security/      JWT issuing/validation, request filter, current-user access
├── service/       application services (auth, users, policies, Shared Library, test cases, ...)
│   └── xacml/       evaluation, Shared Library loading and the XACML tools
└── web/           REST controllers, request/response DTOs, global error handling
```
