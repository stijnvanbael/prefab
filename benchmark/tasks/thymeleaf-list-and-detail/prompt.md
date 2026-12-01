The library (`com.example.library.Book`) is managed through the REST API (`POST /books` exists). Librarians now want to
browse the catalogue in a web browser, without JavaScript:

- `GET /ui/books` is a page that lists the books, 20 per page, sorted by title. A librarian can filter by exact `author`
  with a form field named `author`; the filter and the page stay in the URL (`/ui/books?author=Le+Guin&page=1`), so the
  address can be bookmarked.
- Every book on the list links to its page, `GET /ui/books/{id}`, which shows the title, author and page count.
- Staff keep an `internalNote` on each book. It must never be shown on any page, and never returned by the REST API.
- `staffMemo` is returned by the REST API but is internal to staff screens: it must not appear on generated list or detail pages.
- Put the price column before the other book columns. The German label for the title is “Buchtitel”, and the German help text on the create form is “Der Titel im Katalog”.
- With a German request locale, show the price `1234.50` as `1.234,50`, the date `2026-12-31` as `31.12.2026`, and the `PUBLISHED` choice as “Veröffentlicht”.
- A book that does not exist answers with a "not found" page and status 404.
