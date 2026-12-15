The book catalogue (`com.example.catalog.Book`) works, but we want to stop generating code while the build runs. From
now on the team maintains the controller, service, repository, request and response classes and the database
migration by hand, so they must live in this project's own source folders, where we can read and edit them.

Do this without changing behaviour:

- `POST /books` and `GET /books/{id}` answer exactly as before, and the database schema stays the same.
- `pom.xml` no longer declares the annotation processor, and the project still builds and passes its tests.
- Do not rewrite the classes: what the build generates today is what we want to keep, as plain source code.
