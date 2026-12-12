# Endpoint security

**Budget:** 750 tokens. **Verified example:** [secured Product operations](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and [security integration tests](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/ShowcaseSecurityAndDocumentationIntegrationTest.java).

Set `security = @Security(role = "...")` or `security = @Security(authority = "...")` on the specific REST operation that needs a rule. Configure authentication with `prefab-security` and Spring Security.

**Rules**
- `role` follows Spring's `ROLE_` prefix; `authority` is exact.
- Test anonymous, unauthorized and authorized access.
- Exposed polymorphic variants sharing one REST endpoint must declare the same `@RequestGroup` and security rule, or use separate routes.
- Give exposed polymorphic variants without request bodies separate REST routes.
- Set `prefab.security.require-authentication=true` so an application without a `SecurityFilterChain` fails to start instead of serving anonymous endpoints. Use `prefab.security.public-api=true` only for an API that is public on purpose or secured outside the application.
- Configure `spring.security.oauth2.resourceserver.jwt.audiences` and `prefab.security.require-audience=true`; otherwise tokens issued for other applications are accepted.
- Docs and Actuator (except `health`) require authentication; open docs with `prefab.security.public-docs=true` in `application-local.yml` only. Never permit `/**` or `/actuator/**`.
- Cross-origin browser calls answer `403` until `prefab.security.cors.allowed-origins` lists the exact origin, with `allowed-methods` and `allowed-headers` limited to what it uses. Never allow `*` or permit `OPTIONS` to make a browser work. Behind a TLS proxy set `server.forward-headers-strategy=framework`; relax `server.servlet.session.cookie.secure` only in `application-local.yml`.
- To make an endpoint public, set `security = @Security(publicAccess = true)` on that operation and permit its route in an `HttpSecurityCustomizer`; do not add a competing filter chain. `target/prefab/security-report.md` lists every anonymous endpoint.
- To take over the default API chain, declare a `SecurityFilterChain` bean named `rootSecurityFilterChain`; name any supplemental path-scoped chain differently and order it before the default.
- With `prefab-thymeleaf`, generated browser routes use the same operation rules. `prefab-security` adds a CSRF-enabled session/form-login chain for `/ui/**` while keeping the API's JWT chain stateless.

**Common mistake:** using `@Security(enabled = false)` to make an endpoint public. It does not declare it public, and the generated security conformance test fails once a permit rule opens it. Never add a permit rule just to make that test pass.

Details: [security guide](../feature-guides.md#719-security-and-api-documentation), [`@Security`](../annotation-reference.md#security).
