# Secure default setup

**Budget:** 750 tokens. **Verified example:** [secured Product operations](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and [security integration tests](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/ShowcaseSecurityAndDocumentationIntegrationTest.java).

This is the baseline every application keeps while it grows. Start here, and change a feature without loosening any line of it.

**Baseline**
- Add `prefab-security`; configure the JWT resource server (`issuer-uri` or `jwk-set-uri`) per environment.
- Set `prefab.security.require-authentication=true` and `prefab.security.require-audience=true`, with `spring.security.oauth2.resourceserver.jwt.audiences` naming this application.
- Give every new operation a rule on its operation annotation: `security = @Security(role = "...")` or `authority = "..."`. Without one, any authenticated user may call it.
- Make an endpoint public only with `@Security(publicAccess = true)` plus a permit rule for that one route in an `HttpSecurityCustomizer`. Check `target/prefab/security-report.md`: every `ANONYMOUS` row must be one you meant.
- Keep docs and Actuator closed; `prefab.security.public-docs=true` belongs in `application-local.yml` only.
- Test anonymous (`401`), wrong role (`403`) and right role for each new operation.

**Fixes for failures**
- A test gets `403` or `401`: give the test user the role the operation requires (`user("x").roles("ADMIN")`). Never relax the rule or the chain.
- A test gets `200` where `403` is expected: the operation has no `@Security` rule; add it.
- The startup fails with no `SecurityFilterChain` or no audience: add `prefab-security` or the audience. Never set `prefab.security.public-api=true` to silence it unless the API is public on purpose or secured by a gateway.
- A browser or tool is refused: configure `prefab.security.cors.allowed-origins`, or use `application-local.yml` for the docs. Never permit `/**`, `/actuator/**` or `OPTIONS`.
- A conformance test fails after a permit rule: the endpoint is not declared public. Remove the rule, or declare it deliberately.

**Common mistake:** making a failing test pass by weakening security: `@Security(enabled = false)`, `anyRequest().permitAll()`, `public-api=true`, a second filter chain or a mock that skips authentication. Fix the test's user or the missing rule instead.

Details: [endpoint security](endpoint-security.md), [security guide](../feature-guides.md#719-security-and-api-documentation).
