---
id: decision-030
title: Rate limit and input limits
date: '2026-12-11'
status: accepted
related_tasks:
  - TASK-520
  - TASK-427
  - TASK-516
---

## Context

Nothing limited how often a client may call a generated endpoint, how long a search text may be, or how large a JSON body
may be. Spring bounds multipart uploads and form posts, but not a JSON body, and Spring Data web only bounds the page
size of REST requests. A type-ahead search builds a regular expression that grows with its text
(`TypeaheadQuery.initialsRegex`), so a long text costs the database much more than a normal request. Decision-027 says
that a hardening which could reject legitimate traffic ships as an opt-in in 1.x and flips in 2.0.

## Decision

- **Text length is limited in the generated services**, not in a controller, so every frontend gets it
  (`InputLimits`, `prefab.input.max-search-length`, default 256). It applies to every text parameter of `@GetList` and the
  `query` of `@Autocomplete`, and answers `400` through `BadRequestException`. 256 characters is far more than a person
  types into a filter, so the limit ships on in 1.x like the page-size cap of TASK-427. The services take an
  `InputLimits` constructor dependency, as they took `ListPaging`.
- **Rate limiting is an interceptor of `prefab-rest` over a `RateLimiter` SPI in `prefab-core`.** The client is the
  authenticated principal, or the remote address of an anonymous request. The default `InMemoryRateLimiter` is a token
  bucket per client (`capacity` tokens, refilled over `refill-period`) and answers `429` with `Retry-After`. It is
  **opt-in in 1.x** (`prefab.rate-limit.enabled=false`), because no default limit is safe for every traffic pattern,
  and **planned to be on in 2.0**. The lenient default is listed under Deprecations in the changelog with
  `Not automated`, and in `upgrading.md`.
- **An application replaces the limiter by declaring a `RateLimiter` bean** (`@Implementable`), which is how a count is
  shared between instances.
- **Body size is limited by a servlet filter** (`prefab.request.max-body-size`, default 10 MB, equal to Spring's default for
  a whole multipart request), because Spring has no limit for a JSON body. Multipart requests keep following
  `spring.servlet.multipart.*`.

## Why not Bucket4j

Bucket4j implements the same token bucket and has distributed backends, but the in-memory case needs about 100 lines, the
extra dependency would reach every `prefab-core` user (the SPI lives there), and its distributed backends are chosen per
application anyway (Redis, Hazelcast, JDBC). Applications that want Bucket4j implement `RateLimiter` with it, and the
Javadoc of `RateLimiter` shows how. Prefab keeps the dependency list minimal and does not choose a store for you.

## Consequences

- The in-memory limiter counts per instance: with N instances a client may make N times the capacity. The configuration
  reference says so.
- The interceptor runs after the security filter chain, so it never sees requests that fail authentication. Throttling
  failed logins belongs to the identity provider or a gateway, and the documentation says so.
- A client behind a proxy shares the proxy's address unless `server.forward-headers-strategy` is set. Prefab does not
  read `X-Forwarded-For` itself, because trusting that header would let a client choose its own bucket.
- The request body filter cuts off a body without `Content-Length` when it passes the limit, which the client sees as
  `400`, not `413`: the failure happens while the body is being read.
- 2.0 must turn `prefab.rate-limit.enabled` on, with a changelog entry that is `Not automated`.
