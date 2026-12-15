package com.example.catalog.application;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateBookRequest(
        @NotNull(payload = {}, groups = {}, message = "{jakarta.validation.constraints.NotNull.message}") @Size(min = 0, max = 200, payload = {}, groups = {}, message = "{jakarta.validation.constraints.Size.message}") String title,
        @NotNull(payload = {}, groups = {}, message = "{jakarta.validation.constraints.NotNull.message}") @Size(max = 255) String author,
        @NotNull(payload = {}, groups = {}, message = "{jakarta.validation.constraints.NotNull.message}") @Size(max = 255) String isbn,
        int publicationYear) {
    public static Builder<?> builder() {
        return new Builder<>();
    }

    public Builder<?> toBuilder() {
        var builder = new Builder<>();
        builder.title = this.title;
        builder.author = this.author;
        builder.isbn = this.isbn;
        builder.publicationYear = this.publicationYear;
        return builder;
    }

    public static class Builder<SELF extends Builder<SELF>> {
        private String title;

        private String author;

        private String isbn;

        private int publicationYear;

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

        public CreateBookRequest build() {
            return new CreateBookRequest(title, author, isbn, publicationYear);
        }
    }
}
