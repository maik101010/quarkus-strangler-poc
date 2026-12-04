package com.example.strangler.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.example.strangler.api.GatewayException;
import com.example.strangler.config.StranglerConfiguration;

class RouteRegistryTest {

    @Test
    void returnsNotFoundWhenCallerAndDefaultRouteAreMissing() {
        TestConfiguration configuration = new TestConfiguration();
        configuration.routes.put("caller-a", new TestRoute(
                URI.create("http://service-one:8080"),
                "/data1",
                Duration.ofSeconds(2)));

        RouteRegistry registry = new RouteRegistry(configuration);

        GatewayException exception = assertThrows(
                GatewayException.class,
                () -> registry.select("unknown"));

        assertEquals(404, exception.status());
        assertEquals("ROUTE_NOT_FOUND", exception.code());
    }

    @Test
    void rejectsMalformedRouteAtStartup() {
        TestConfiguration configuration = new TestConfiguration();
        configuration.routes.put("invalid", new TestRoute(
                URI.create("ftp://service"),
                "/data",
                Duration.ofSeconds(2)));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> new RouteRegistry(configuration));

        assertEquals(
                "Invalid route 'invalid': base-uri must be an absolute HTTP or HTTPS URI without query or fragment",
                exception.getMessage());
    }

    private static final class TestConfiguration implements StranglerConfiguration {

        private final Map<String, Route> routes = new HashMap<>();

        @Override
        public Map<String, Route> routes() {
            return routes;
        }

        @Override
        public Optional<Route> defaultRoute() {
            return Optional.empty();
        }

        @Override
        public Duration connectTimeout() {
            return Duration.ofSeconds(2);
        }
    }

    private record TestRoute(
            URI baseUri,
            String path,
            Duration timeout) implements StranglerConfiguration.Route {
    }
}
