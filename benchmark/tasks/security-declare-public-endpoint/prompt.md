The blog API (`com.example.blog.Article`) is secured with OAuth2 bearer tokens: every request currently needs an
authenticated user. Readers who follow a link to one article are anonymous, so:

- `GET /articles/{id}` must be accessible without authentication;
- listing articles (`GET /articles`) and creating them (`POST /articles`) still require an authenticated user
  (`401 Unauthorized` otherwise);
- reviewers must be able to see which endpoints are public. The security report that the build writes to
  `target/prefab/security-report.md` has to list `GET /articles/{id}` as public, and no other endpoint.
