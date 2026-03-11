package com.flashdeal.app.domain.order;

import static com.flashdeal.app.domain.validator.Validator.*;

public record Address(
        String street,
        String city,
        String zipCode,
        String country,
        String state,
        String detailAddress) {
    public Address {
        validateNotEmpty(street, "Street");
        validateNotEmpty(city, "City");
        validateNotEmpty(zipCode, "ZipCode");
        validateNotEmpty(country, "Country");

        if (country.length() != 2) {
            throw new IllegalArgumentException("Country code must be 2 characters");
        }
    }

    // backward-compatible constructor for existing callers
    public Address(String street, String city, String zipCode, String country) {
        this(street, city, zipCode, country, null, null);
    }
}
