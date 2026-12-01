The library (`com.example.library.Book`) can already be browsed in a web browser (`GET /ui/books`, `GET /ui/books/{id}`).
Readers may browse the catalogue, but only librarians may change it. Librarians now want to maintain the catalogue in
the browser too, without JavaScript:

- A librarian can add a book with a form. A book has a title (required, at most 80 characters), an author (required)
  and a number of pages (at least 1). When the form is wrong, the page is shown again with the problem next to the
  field and everything the librarian typed still filled in; nothing is saved. When it is right, the librarian lands on
  the page of the new book, which tells them the book was created.
- A librarian can change the title and the number of pages of an existing book. The form starts with the current
  values. A librarian can also mark a book as withdrawn (the book already has a `withdrawn` flag) with one button, which needs no input.
- A librarian can delete a book, but only after being asked to confirm it.
- Staff keep an `internalNote` on each book and may enter it when adding a book. Once saved it must never be shown on any page or in the edit form, and never returned by the REST API.
- A reader without the librarian role sees no links or actions they cannot use and cannot open a librarian-only form or submit a librarian-only action. Browser forms work with CSRF protection; REST clients continue using bearer-token authentication.
