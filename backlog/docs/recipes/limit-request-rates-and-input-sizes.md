# Limit request rates and input sizes

**Budget:** 750 tokens. **Verified example:** [service rules test](../../../examples/showcase-inmemory/src/test/java/be/appify/prefab/example/showcase/ListServiceRulesTest.java) and [filtered list integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductListIntegrationTest.java).

Write no code. Configure the limits with `prefab.*` properties; the generated services and the REST frontend enforce them.

**Rules**
- Throttle clients with `prefab.rate-limit.enabled=true`, and tune `capacity` (default 100) and `refill-period` (default `1m`). An over-limit request answers `429` with `Retry-After`. It is off by default in 1.x.
- A client is the authenticated principal, or the remote address when anonymous; behind a proxy set `server.forward-headers-strategy`. Counts live in one instance; to share them, define a `RateLimiter` bean (for example Bucket4j with Redis).
- Search, filter and autocomplete text over `prefab.input.max-search-length` (default 256) answers `400` in the service, for every frontend. Never add a length check to a controller or filter; lower the property instead.
- Bodies over `prefab.request.max-body-size` (default 10MB) answer `413`. Uploads follow `spring.servlet.multipart.max-file-size` (1MB) and `max-request-size` (10MB); raise them on purpose and add `@FileSize` on the field.
- Rejected requests (401, 403, 404, 429, 400) are already logged and counted as security events (`prefab.security.events`) with a pseudonymous principal; set `prefab.security.events.pseudonym-key` from a secret, and do not log principals or bodies yourself ([security events](../feature-guides.md#719-security-and-api-documentation)).
- Test the 429 with a low `capacity`, and the text limit by calling the service as well as the endpoint.

**Common mistake:** adding `bucket4j`, a servlet filter or a `@Size` check on query parameters. The built-in limiter, the service limit and the body limit already cover them, and a hand-written copy only covers the REST frontend.

Details: [request limits](../configuration.md#request-limits), [security guide](../feature-guides.md#719-security-and-api-documentation).
