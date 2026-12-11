We are building a personal notes API as a Spring Boot application with Prefab. The project is empty; put the code in
package `com.example.notes`. The API is secured with OAuth2 bearer tokens, and the name of the authenticated user
identifies the owner of a note.

**User story.** As a user, I want to keep private notes, and I must never see or change the notes of another user.

Acceptance criteria:

1. `POST /notes` with `{"title": "Groceries", "text": "Milk"}` creates a note (`201 Created`, `Location` header ending
   in the id). The owner is the authenticated user; clients never send it in the body. `GET /notes/{id}` returns `id`,
   `title` and `text`. The title is required (`400 Bad Request` otherwise).
2. `GET /notes` lists the notes of the authenticated user as a page, and `GET /notes?title=<title>` only those with
   that title.
3. `PUT /notes/{id}` with a new title and text changes a note, and `DELETE /notes/{id}` removes it (`204 No Content`).
4. Another user's note is `404 Not Found` for reading, changing and deleting, and never appears in a list.
5. Users with the authority `ROLE_ADMIN` see and manage the notes of every user.
6. Unauthenticated requests get `401 Unauthorized`.
