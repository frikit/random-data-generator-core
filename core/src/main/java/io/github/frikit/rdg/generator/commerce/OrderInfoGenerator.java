/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.commerce;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.datetime.DateGenerator;
import io.github.frikit.rdg.generator.finance.CurrencyGenerator;
import io.github.frikit.rdg.generator.identifier.UuidGenerator;
import io.github.frikit.rdg.generator.location.AddressInfo;
import io.github.frikit.rdg.generator.location.AddressInfoGenerator;
import io.github.frikit.rdg.generator.user.PersonInfo;
import io.github.frikit.rdg.generator.user.PersonInfoGenerator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Generates structured order payloads with coherent totals and linked customer/shipping data.
 *
 * <p>An order is placed in the two years before the configured clock's day: its {@code orderedOn} is
 * from the same day two years earlier to yesterday, in the clock's zone. Fix the clock
 * ({@link GeneratorConfig.Builder#clock(java.time.Clock)}) when the dates of a seed must repeat.
 */
public final class OrderInfoGenerator implements Generator<OrderInfo> {

    private static final String[] ORDER_STATUSES = {"PENDING", "CONFIRMED", "PROCESSING", "SHIPPED", "DELIVERED"};

    private final GeneratorConfig config;
    private final Random random;
    private final UuidGenerator uuidGenerator;
    private final DateGenerator dateGenerator;
    private final CurrencyGenerator currencyGenerator;
    private final PersonInfoGenerator personInfoGenerator;
    private final ProductInfoGenerator productInfoGenerator;
    private final @org.jspecify.annotations.Nullable AddressInfoGenerator shippingAddressGenerator;

    /**
     * Creates an order-info generator using default configuration ({@link Locale#US}).
     */
    public OrderInfoGenerator() {
        this(GeneratorConfig.defaults());
    }

    /**
     * Creates an order-info generator for the specified locale.
     *
     * @param locale locale to use
     */
    public OrderInfoGenerator(Locale locale) {
        this(GeneratorConfig.builder()
                .locale(Objects.requireNonNull(locale, "locale must not be null"))
                .build());
    }

    /**
     * Creates an order-info generator using explicit configuration.
     *
     * @param config generator configuration
     */
    public OrderInfoGenerator(GeneratorConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
        this.uuidGenerator = new UuidGenerator(config.forChildStream("uUID"));
        this.dateGenerator = new DateGenerator(config.forChildStream("date"));
        this.currencyGenerator = new CurrencyGenerator(config.forChildStream("currency"));
        this.personInfoGenerator = new PersonInfoGenerator(config.forChildStream("personInfo"));
        this.productInfoGenerator = new ProductInfoGenerator(config.forChildStream("productInfo"));
        this.shippingAddressGenerator = null;
    }

    /**
     * Creates an order-info generator using explicit configuration and an independent shipping-address generator.
     *
     * @param config generator configuration
     * @param shippingAddressGenerator shipping-address generator to use instead of the customer's home address
     */
    public OrderInfoGenerator(GeneratorConfig config, AddressInfoGenerator shippingAddressGenerator) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
        this.uuidGenerator = new UuidGenerator(config.forChildStream("uUID"));
        this.dateGenerator = new DateGenerator(config.forChildStream("date"));
        this.currencyGenerator = new CurrencyGenerator(config.forChildStream("currency"));
        this.personInfoGenerator = new PersonInfoGenerator(config.forChildStream("personInfo"));
        this.productInfoGenerator = new ProductInfoGenerator(config.forChildStream("productInfo"));
        this.shippingAddressGenerator =
                Objects.requireNonNull(shippingAddressGenerator, "shippingAddressGenerator must not be null");
    }

    @Override
    public OrderInfo generate() {
        PersonInfo customer = personInfoGenerator.generate();
        ProductInfo product = productInfoGenerator.generate();
        int quantity = random.nextInt(1, 6);
        BigDecimal unitPrice = amountBetween(5.00, 500.00);
        BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal shipping = amountBetween(0.00, 25.00);
        BigDecimal tax = subtotal.multiply(BigDecimal.valueOf(0.05 + (random.nextDouble() * 0.15)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(shipping).add(tax).setScale(2, RoundingMode.HALF_UP);
        AddressInfo shippingAddress =
                shippingAddressGenerator == null ? customer.address() : shippingAddressGenerator.generate();
        return new OrderInfo(
                prefixedId("ORD"),
                ORDER_STATUSES[random.nextInt(ORDER_STATUSES.length)],
                orderedOn(),
                currencyGenerator.generate(config.getLocale()),
                quantity,
                unitPrice,
                subtotal,
                shipping,
                tax,
                total,
                customer,
                product,
                shippingAddress);
    }

    /**
     * Returns the configured locale.
     */
    public Locale getLocale() {
        return config.getLocale();
    }

    private LocalDate orderedOn() {
        LocalDate today = LocalDate.now(config.getClock());
        return dateGenerator.between(today.minusYears(2), today.minusDays(1));
    }

    private BigDecimal amountBetween(double min, double max) {
        return BigDecimal.valueOf(min + (random.nextDouble() * (max - min))).setScale(2, RoundingMode.HALF_UP);
    }

    private String prefixedId(String prefix) {
        String compact = uuidGenerator.generateV4String().replace("-", "").toUpperCase(Locale.ROOT);
        return prefix + "-" + compact.substring(0, 12);
    }
}
