Books (`com.example.library.Book`) have a `title`, an `author` and a `pages` count. Extend the list endpoint so that a
generated frontend can build a search screen from the application's OpenAPI document (`/v3/api-docs`):

- `GET /books?query=<text>` returns the books whose title or author contains every word of the text, ignoring case.
- Without a sort request the list is ordered by title, ascending.
- The books are identified to a person by their title.

The OpenAPI document must tell a client which `BookResponse` properties `query` searches, what the default sort of the
list is, and which property is the title of a book, using Prefab's vendor extensions rather than prose in a
description.
