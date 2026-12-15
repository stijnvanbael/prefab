package com.example.catalog.application;

import com.example.catalog.Book;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.validation.Valid;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class BookService {
    private static final Logger log = LoggerFactory.getLogger(BookService.class);

    private final BookRepository bookRepository;

    private final ObservationRegistry observationRegistry;

    public BookService(BookRepository bookRepository, ObservationRegistry observationRegistry) {
        this.bookRepository = bookRepository;
        this.observationRegistry = observationRegistry;
    }

    public String create(@Valid CreateBookRequest request) {
        var prefabObservation = Observation.createNotStarted("prefab.service.operation", observationRegistry);
        prefabObservation.lowCardinalityKeyValue("aggregate", "Book");
        prefabObservation.lowCardinalityKeyValue("operation", "create");
        prefabObservation.lowCardinalityKeyValue("outcome", "success");
        prefabObservation.start();
        var prefabObservationScope = prefabObservation.openScope();
        try {
            log.debug("Creating new {}", Book.class.getSimpleName());
            var aggregate = new Book(request.title(), request.author(), request.isbn(), request.publicationYear());
            bookRepository.save(aggregate);
            return aggregate.id().id();
        }
        catch (RuntimeException | Error error) {
            prefabObservation.error(error);
            prefabObservation.lowCardinalityKeyValue("outcome", "error");
            throw error;
        }
        finally {
            prefabObservationScope.close();
            prefabObservation.stop();
        }
    }

    public Optional<Book> getById(String id) {
        var prefabObservation = Observation.createNotStarted("prefab.service.operation", observationRegistry);
        prefabObservation.lowCardinalityKeyValue("aggregate", "Book");
        prefabObservation.lowCardinalityKeyValue("operation", "getById");
        prefabObservation.getContext().put("prefab.aggregateId", id);
        prefabObservation.lowCardinalityKeyValue("outcome", "success");
        prefabObservation.start();
        var prefabObservationScope = prefabObservation.openScope();
        try {
            log.debug("Getting {} by id: {}", Book.class.getSimpleName(), id);
            return bookRepository.findById(id);
        }
        catch (RuntimeException | Error error) {
            prefabObservation.error(error);
            prefabObservation.lowCardinalityKeyValue("outcome", "error");
            throw error;
        }
        finally {
            prefabObservationScope.close();
            prefabObservation.stop();
        }
    }
}
