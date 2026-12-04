package com.example.strangler.http;

public record DestinationResponse(
        int status,
        byte[] body,
        String contentType,
        String correlationId) {
}
