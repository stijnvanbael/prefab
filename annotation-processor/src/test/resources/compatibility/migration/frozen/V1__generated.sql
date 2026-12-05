CREATE TABLE "catalog" (
  "id" VARCHAR (255) NOT NULL,
  "version" BIGINT NOT NULL,
  "name" VARCHAR (255) NOT NULL,
  "sku" VARCHAR (255) NOT NULL,
  "description" VARCHAR (255),
  "stock" INTEGER NOT NULL,
  "active" BOOLEAN NOT NULL,
  "price" DECIMAL (19, 4) NOT NULL,
  "created_at" TIMESTAMP NOT NULL,
  "status" VARCHAR (255) NOT NULL,
  "address_street" VARCHAR (255) NOT NULL,
  "address_city" VARCHAR (255) NOT NULL,
  PRIMARY KEY("id")
);

CREATE INDEX "catalog_name_ix" ON "catalog" ("name");

CREATE UNIQUE INDEX "catalog_sku_uk" ON "catalog" ("sku");

CREATE TABLE "catalog_entry" (
  "catalog" VARCHAR (255) NOT NULL REFERENCES "catalog"("id"),
  "label" VARCHAR (255) NOT NULL,
  "quantity" INTEGER NOT NULL,
  "notes" VARCHAR (255)[] NOT NULL,
  "catalog_key" INTEGER NOT NULL,
  PRIMARY KEY("catalog", "catalog_key")
);

CREATE INDEX "catalog_entry_catalog_ix" ON "catalog_entry" ("catalog");

