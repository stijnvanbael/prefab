Customers register with `POST /customers` (`name` and an optional free-text `note`), and the application publishes
`com.example.crm.CustomerRegistered` on the Kafka topic `customers`. The loyalty programme
(`com.example.loyalty.LoyaltyAccount`) opens an account for every customer it hears about.

Other teams can write to the `customers` topic too, and a message from a faulty or compromised producer must not be
able to exhaust the memory of this application. Make the application refuse every event on that topic that is larger
than 2 KB: it is not processed and opens no loyalty account, while the events around it keep being handled normally.
Customers with a short note still get their loyalty account.

Do not change the Java code of the application.
