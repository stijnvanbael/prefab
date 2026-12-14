Aggregate `com.example.catalog.Product` (`POST /products`, `PUT /products/{id}`) accepts any `name` and `price`. Add
validation so that an invalid request is rejected with `400 Bad Request` and nothing is stored or changed, both when a
product is created and when its name and price are updated:

- `name` is required, must not be blank and is at most 60 characters long;
- `price` is required, positive, and has at most 2 digits after the decimal point.

State each rule once, on the aggregate, rather than repeating it for the create and the update. Valid requests keep
returning `201 Created` and `200 OK`.
