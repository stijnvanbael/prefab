Warehouse items (`com.example.warehouse.Item`) have a `name` and now also a `zone`, the part of the warehouse they are in.
The zone is part of the URL, not of the JSON body:

- `POST /items/{zone}` with the body `{"name": "bolt"}` creates an item in that zone and responds `201 Created`;
- `PUT /items/{id}/move/{zone}` (no request body) moves the item to another zone and responds `200 OK`.

`GET /items/{id}` shows the `name` and the `zone`.
