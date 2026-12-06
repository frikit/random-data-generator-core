/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.commerce;

/**
 * GoFakeit-style product payload.
 *
 * <p>A generated payload is of one product: its name and its description are written from the same
 * adjective and product, and its material is the one in the name.
 *
 * @param name        product name
 * @param description product description, of the product the name gives
 * @param category    product category/department
 * @param material    product material, the one in the name
 * @param upc         UPC-A value
 * @param isbn        ISBN-13 value
 */
public record ProductInfo(String name, String description, String category, String material, String upc, String isbn) {}
