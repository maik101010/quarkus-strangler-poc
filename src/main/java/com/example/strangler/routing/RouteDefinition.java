package com.example.strangler.routing;

import java.net.URI;
import java.time.Duration;

public record RouteDefinition(
        String name,
        URI baseUri,
        String path,
        Duration timeout) {

    public URI destinationUri(String rawQuery) {
        String base = baseUri.toString();
        String destination;

        if (base.endsWith("/") && path.startsWith("/")) {
            destination = base.substring(0, base.length() - 1) + path;
        } else if (!base.endsWith("/") && !path.startsWith("/")) {
            destination = base + "/" + path;
        } else {
            destination = base + path;
        }

        if (rawQuery != null && !rawQuery.isBlank()) {
            destination = destination + "?" + rawQuery;
        }

        return URI.create(destination);
    }
}
