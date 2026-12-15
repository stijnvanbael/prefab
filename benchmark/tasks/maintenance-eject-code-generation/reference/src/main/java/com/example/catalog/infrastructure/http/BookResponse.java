package com.example.catalog.infrastructure.http;

import be.appify.prefab.core.service.Reference;
import com.example.catalog.Book;

public record BookResponse(Reference<Book> id, long version, String title, String author,
        String isbn, int publicationYear) {
    public static BookResponse from(Book aggregateRoot) {
        return new BookResponse(aggregateRoot.id(),
                aggregateRoot.version(),
                aggregateRoot.title(),
                aggregateRoot.author(),
                aggregateRoot.isbn(),
                aggregateRoot.publicationYear());
    }

    public static Builder<?> builder() {
        return new Builder<>();
    }

    public Builder<?> toBuilder() {
        var builder = new Builder<>();
        builder.id = this.id;
        builder.version = this.version;
        builder.title = this.title;
        builder.author = this.author;
        builder.isbn = this.isbn;
        builder.publicationYear = this.publicationYear;
        return builder;
    }

    public static class Builder<SELF extends Builder<SELF>> {
        private Reference<Book> id;

        private long version;

        private String title;

        private String author;

        private String isbn;

        private int publicationYear;

        public SELF id(Reference<Book> id) {
            this.id = id;
            return self();
        }

        public SELF version(long version) {
            this.version = version;
            return self();
        }

        public SELF title(String title) {
            this.title = title;
            return self();
        }

        public SELF author(String author) {
            this.author = author;
            return self();
        }

        public SELF isbn(String isbn) {
            this.isbn = isbn;
            return self();
        }

        public SELF publicationYear(int publicationYear) {
            this.publicationYear = publicationYear;
            return self();
        }

        @SuppressWarnings("unchecked")
        protected SELF self() {
            return (SELF) this;
        }

        public BookResponse build() {
            return new BookResponse(id, version, title, author, isbn, publicationYear);
        }
    }
}
