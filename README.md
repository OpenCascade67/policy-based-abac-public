# policy-based-abac
Solution contains PAP and PDP components for XACML 3.0 attribute-based access control.

- `pap-ui-react` - React UI for policy administration and testing: XACML policy and policy set editor (form and XML),
  Shared Library, import/export, test cases and roles
- `pap-api-java` - Java 21 / Spring Boot Policy Administration Point (see its README)
- `pdp-api-java` - Java 21 / Spring Boot Policy Decision Point: evaluates the PAP's policies for applications,
  in simple JSON or the XACML 3.0 JSON Profile (see its README)
- `xacml-core-java` - the XACML 3.0 model and engine both Java apps build in: validation, XML read/write,
  JSON, request parsing, evaluation (the standard combining algorithms and function library) and the Markdown description

## Policies

Policies are XACML 3.0 `Policy` and `PolicySet` documents, each with a PAP name and description, stored as JSON.
A document is identified by its XACML id and version; a policy set may contain policies and policy sets or refer
to stored ones by id and version pattern.

The Shared Library holds rules, targets and components (attributes, values, matches and condition groups) that
documents use by reference; a change to a shared item applies to every document that uses it, and an item in use
cannot be deleted. Exported XML writes shared items in place, marked so an import into the same library links
them again.

When a request is evaluated against "all policies", the documents that no other stored document refers to are
evaluated together with deny-overrides. Policies stored in the earlier, pre-XACML format are converted when read.

## Running locally

| Component | Start (from its folder) | Address |
| --- | --- | --- |
| PAP API | `mvnw spring-boot:run` | http://localhost:5200 |
| PDP API | `mvnw spring-boot:run` | http://localhost:5300 (reads `../pap-api-java/data`) |
| UI | `npm i && npm run dev` | http://localhost:5173 |

`xacml-core-java` is not built on its own: both Java apps compile its sources, and `pap-api-java` runs its tests.

Policies saved in the PAP take effect in the PDP within a couple of seconds, without a restart.
