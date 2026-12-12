The blog API (`com.example.blog.Article`) is secured with OAuth2 bearer tokens. The single-page application of the
blog runs in the browser at `https://blog.example.org` and has to call the API from there: it reads articles
(`GET /articles`), creates them (`POST /articles`) and sends an `Authorization` header and a JSON body.

- Allow exactly that origin to call the API from the browser, including the preflight request, for `GET` and `POST`.
- Every other origin keeps being rejected, and so does a method that the single-page application does not need
  (`DELETE`).
- The endpoints themselves keep requiring authentication.

Do not change the Java code of the application.
