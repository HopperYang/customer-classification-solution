package com.bank.rating.domain;

public enum CustomerType {
    BASE, RETAIL, PRIVATE;

    public static CustomerType fromString(String value) {
        return CustomerType.valueOf(value.toUpperCase());
    }
}
