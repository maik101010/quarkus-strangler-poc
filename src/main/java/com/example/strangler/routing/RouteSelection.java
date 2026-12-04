package com.example.strangler.routing;

public record RouteSelection(
        String normalizedCaller,
        RouteDefinition route,
        boolean fallback) {
}
