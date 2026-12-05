package com.yubi.bond;

import java.time.LocalDate;

/** One pricing job: either yield -> price (value is a decimal yield) or clean price -> yield. */
public record PricingRequest(Bond bond, LocalDate settle, Mode mode, double value) {

    public enum Mode {
        YIELD, PRICE;

        public static Mode parse(String s) {
            return switch (s.trim().toUpperCase()) {
                case "YIELD" -> YIELD;
                case "PRICE" -> PRICE;
                default -> throw new IllegalArgumentException("mode must be YIELD or PRICE, got: " + s);
            };
        }
    }
}
