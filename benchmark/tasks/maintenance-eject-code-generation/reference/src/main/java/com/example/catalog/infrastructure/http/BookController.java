package com.example.catalog.infrastructure.http;

import com.example.catalog.Book;
import com.example.catalog.application.BookService;
import com.example.catalog.application.CreateBookRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(
        path = "books"
)
public class BookController {
    private final BookService service;

    BookController(BookService service) {
        this.service = service;
    }

    private static ResponseEntity<BookResponse> toResponse(Optional<Book> aggregateRoot) {
        return aggregateRoot
                    .map(BookResponse::from)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
    }

    @RequestMapping(
            method = RequestMethod.GET,
            path = "/{id}"
    )
    public ResponseEntity<BookResponse> getById(@PathVariable String id) {
        return toResponse(service.getById(id));
    }

    @RequestMapping(
            method = RequestMethod.POST,
            path = ""
    )
    public ResponseEntity<Void> create(@Valid @RequestBody CreateBookRequest request) {
        var id = service.create(request);
        return ResponseEntity.created(URI.create("/books/" + id)).build();
    }
}
