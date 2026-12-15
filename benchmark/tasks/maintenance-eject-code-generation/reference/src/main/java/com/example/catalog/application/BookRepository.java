package com.example.catalog.application;

import com.example.catalog.Book;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;

public interface BookRepository extends CrudRepository<Book, String>, PagingAndSortingRepository<Book, String> {
}
