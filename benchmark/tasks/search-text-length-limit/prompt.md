Products (`com.example.catalog.Product`) can be created and fetched by id. Add a list endpoint:

- `GET /products` returns a page of products in the standard Spring Data page JSON format (the products are in the
  `content` array);
- clients can filter with the optional query parameters `name` (products whose name starts with the text) and
  `category` (products in exactly that category).

Nobody types more than 50 characters into these filters, but a script could send thousands, which makes the database
work much harder for no reason. A `name` or `category` longer than 50 characters is rejected with `400 Bad Request`,
and a text of exactly 50 characters is fine. The same rule applies when other code in the application calls
`com.example.catalog.application.ProductService#getList(Pageable, String name, String category)` directly: it throws a
`be.appify.prefab.core.problem.BadRequestException`. The maximum is a setting of the application, not a number in the
Java code.
