The library (`com.example.library.Book`) is managed through the REST API (`POST /books` exists). Librarians now want to
browse the catalogue in a web browser, without JavaScript:

- `GET /ui/books` is a page that lists the books, 20 per page, sorted by title. A librarian can filter by exact `author`
  with a form field named `author`; the filter and the page stay in the URL (`/ui/books?author=Le+Guin&page=1`), so the
  address can be bookmarked.
- Every book on the list links to its page, `GET /ui/books/{id}`, which shows the title, author and page count.
- Staff keep an `internalNote` on each book. It must never be shown on any page, and never returned by the REST API.
- A book that does not exist answers with a "not found" page and status 404.
