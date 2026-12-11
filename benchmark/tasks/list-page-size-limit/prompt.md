Products (`com.example.catalog.Product`) can be created and fetched by id. Add a list endpoint:

- `GET /products` returns a page of products in the standard Spring Data page JSON format (the products are in the
  `content` array, and the page metadata includes `totalElements`);
- clients page with the `page` (zero-based) and `size` query parameters;
- when the client does not ask for a sort order, products are sorted by `name`, A to Z.

A page never holds more than 25 products. A client that asks for `size=1000` gets the first 25, and the same limit
applies when other code in the application calls `com.example.catalog.application.ProductService#getList(Pageable)`
directly. The limit is a setting of the application, not a number in the Java code.
