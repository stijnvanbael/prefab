CREATE TABLE "book" (
  "id" VARCHAR (255) NOT NULL,
  "version" BIGINT NOT NULL,
  "title" VARCHAR (200) NOT NULL,
  "author" VARCHAR (255) NOT NULL,
  "isbn" VARCHAR (255) NOT NULL,
  "publication_year" INTEGER NOT NULL,
  PRIMARY KEY("id")
);

