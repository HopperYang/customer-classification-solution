package com.bank.rating.infrastructure.cep;

public class CepClientException extends RuntimeException {

    public CepClientException(String message) {
        super(message);
    }

    public CepClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
