Aggregate `com.example.billing.Invoice` has an `amount` (`BigDecimal`) and a `serial` number (`BigInteger`). Today
`POST /invoices` accepts any number of digits, so an amount such as `10.005` is stored rounded and a very large value
overflows the column. Make the money and the serial number exact and bounded:

- `amount` has at most 10 digits before the decimal point and at most 2 after it (`1234.50` and
  `99999999.99` are fine, `10.005` and `12345678901.00` are not);
- `serial` is a whole number of at most 20 digits, which is more than a `long` holds (`12345678901234567890` is fine
  and is returned unchanged by `GET /invoices/{id}`, a 21-digit number is not);
- a request that breaks a limit is rejected with `400 Bad Request` and nothing is stored; valid requests keep
  returning `201 Created`. Never round a value silently.
