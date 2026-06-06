package com.bank.rating.infrastructure.cep;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cep")
public record CepProperties(String baseUrl) {
}
