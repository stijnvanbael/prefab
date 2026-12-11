The blog API (`com.example.blog.Article`) is secured with OAuth2 bearer tokens, and its OpenAPI document
(`/v3/api-docs`) and Swagger UI (`/swagger-ui/index.html`) also need a token. Developers who run the application with
the Spring profile `local` are tired of fetching a token just to read the API documentation, so:

- with the profile `local`, `/v3/api-docs` and `/swagger-ui/index.html` are reachable without authentication;
- with any other profile (including none), they still answer `401 Unauthorized` without a token;
- in every profile, the blog endpoints (`GET /articles`) and the Actuator endpoints other than health keep requiring
  authentication.

Do not change the Java code of the application.
