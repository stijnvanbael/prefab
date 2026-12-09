Shops have cash registers (`com.example.retail.CashRegister`) and sales (`com.example.retail.Sale`); a sale is paid
with `POST /sales/{id}/pay`. The company's event platform requires Avro (with the schema registry) for all events.

- When a sale is paid, publish an event `com.example.retail.SalePaid` with the components `sale`
  (`Reference<Sale>`), `cashRegister` (`Reference<CashRegister>`) and `amount` (double) to the Kafka topic `sales`,
  serialized as Avro. Partition by cash register. (`Reference` is `be.appify.prefab.core.service.Reference`.)
- The cash register of the sale handles that event and adds the amount to its `cashInDrawer`.

`GET /cash-registers/{id}` shows `cashInDrawer`.

The application also contains an unrelated shipment event contract defined by AVSC in
`com.example.shipping`. Keep `SalePaid` code-first and ensure its Avro namespace remains `com.example.retail`;
the shipment schema must not supply the namespace for this event.

The project also contains a separate Avro receipt contract outside the application's Spring Boot packages. Keep its
generated standalone serialization conformance test working without starting an application context. The receipt
event carries an `issuedAt` timestamp; its generated conformance test must pass on any machine without hand-written
test data for it.

The test profile selects `prefab.test.containers: true`: application-backed generated conformance tests must inherit
that setting and use the configured Kafka platform codec. Keep the standalone receipt format test independent of
containers.
