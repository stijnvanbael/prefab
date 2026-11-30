The library (`com.example.library.Book`) can already be browsed in a web browser (`GET /ui/books`, `GET /ui/books/{id}`).
The library also wants a page for its visitors, written by hand, without JavaScript:

- `GET /ui/opening-hours` is a page titled "Opening hours" that says "Monday to Friday, 09:00 - 17:00".
- It must look like the rest of the library screens: the same header and menu as the book pages, not a separate page.
- The menu of every screen (the book list, a book's page and the opening hours page itself) links to "Opening hours", next to the
  link to the books. The page must also be listed on the start page of the application, `GET /ui`.
