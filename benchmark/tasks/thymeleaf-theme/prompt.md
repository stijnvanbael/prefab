The library (`com.example.library.Book`) can already be browsed in a web browser (`GET /ui/books`).
The library has a brand color, `#7a1f5c` (plum), and wants its browser screens to use it:

- Links, buttons and the focus outline of every screen use plum in the light appearance. For visitors whose browser prefers a
  dark appearance, use the lighter `#e8a6d0` instead, because plum is too dark on a dark background.
- Only the colors change. The screens must keep Prefab's own styling for everything else, and nothing may be styled inline in a
  page (no `<style>` element, no `style` attribute): the library's content security policy forbids it.
- The stylesheet is a normal static file of the application, served at `/css/brand.css`.
