package com.bank.rating.domain;

public record Branch(
        String mscode,
        String branchName,
        String cityCode,
        String address,
        String businessHours) {
}
