---
layout: page
title: Examples
permalink: /examples/
---

# End-to-End Examples

## Test user fixture

```java
GeneratorConfig cfg = GeneratorConfig.builder()
        .locale(Locale.US)
        .seed(20260303L)
        .build();

FullNameGenerator names = new FullNameGenerator(cfg);
EmailGenerator emails = new EmailGenerator(cfg);
PhoneNumberGenerator phones = new PhoneNumberGenerator(cfg);
StreetAddressGenerator addresses = new StreetAddressGenerator(cfg);

Map<String, Object> user = Map.of(
        "id", Generators.ofUuid(cfg).generate().toString(),
        "name", names.generate(),
        "email", emails.generate(),
        "phone", phones.generate(),
        "address", addresses.generate()
);
```

## Structured person fixture

```java
GeneratorConfig cfg = GeneratorConfig.builder()
        .locale(Locale.US)
        .seed(20260303L)
        .build();

PersonInfo person = Generators.ofPersonInfo(cfg).generate();
CompanyInfo company = Generators.ofCompanyInfo(cfg).generate();
JobInfo job = Generators.ofJobInfo(cfg).generate();
ProductInfo product = Generators.ofProductInfo(cfg).generate();
OrderInfo order = Generators.ofOrderInfo(cfg).generate();
ShipmentInfo shipment = Generators.ofShipmentInfo(cfg).generate();
CreditCardInfo card = Generators.ofCreditCardInfo(cfg).generate();
InvoiceInfo invoice = Generators.ofInvoiceInfo(cfg).generate();
PaymentInfo payment = Generators.ofPaymentInfo(cfg).generate();

assert person.username().equals(person.contact().email().split("@")[0]);
assert company.email().endsWith(company.website().replace("https://www.", ""));
assert job.title().contains(job.profession());
assert product.upc().matches("\\d{12}");
assert order.total().equals(order.subtotal().add(order.shipping()).add(order.tax()));
assert shipment.destination().equals(shipment.recipient().address());
assert card.exp().matches("\\d{2}/\\d{2}");
assert !invoice.dueOn().isBefore(invoice.issuedOn());
assert payment.billingAddress().equals(payment.payer().address());
```

## Batch order data with schema

```java
Field f = Generators.ofField(cfg);

// A schema keeps the order of the map it is given: a LinkedHashMap fixes the column order,
// where Map.of(...) would give another order in another JVM run.
Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
columns.put("orderId", f.bind("code.uuid"));
columns.put("customer", f.bind("person.full_name"));
columns.put("email", f.bind("person.email"));
columns.put("currency", f.bind("finance.currency"));
columns.put("amount", f.bind("finance.money"));
columns.put("shipTo", f.bind("address.street_address"));

Schema orders = Generators.ofSchema(cfg, columns);

List<Map<String, @Nullable Object>> batch = orders.nextRecords(50);
```

`nextRecords(count)` gives `count` records, each a map whose values may be `null`.

## Mixed random strategy in tests

```java
Generator<Integer> stableIds = Generators.ofInt(1000, 9999, GeneratorConfig.builder().seed(77L).build());
Generator<String> uniqueEmails = Generators.unique(Generators.ofEmail());

for (int i = 0; i < 20; i++) {
    int id = stableIds.generate();
    String email = uniqueEmails.generate();
    // assert / save
}
```

## Showcase projects

Whole projects that use the library the way a team would, each with its own build and tests, are in
[random-data-generator-java-examples](https://github.com/frikit/random-data-generator-java-examples),
[random-data-generator-kotlin-examples](https://github.com/frikit/random-data-generator-kotlin-examples) and
[random-data-generator-scala-examples](https://github.com/frikit/random-data-generator-scala-examples).
