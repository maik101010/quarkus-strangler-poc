package com.example.strangler.routing;

import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.jboss.logging.Logger;

import com.example.strangler.api.GatewayException;
import com.example.strangler.config.StranglerConfiguration;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;

@Startup
@ApplicationScoped
public final class RouteRegistry {

    private static final Logger LOG = Logger.getLogger(RouteRegistry.class);

    private final Map<String, RouteDefinition> routes;
    private final RouteDefinition defaultRoute;

    public RouteRegistry(StranglerConfiguration configuration) {
        Map<String, RouteDefinition> validatedRoutes = new HashMap<>();

        for (Map.Entry<String, StranglerConfiguration.Route> entry : configuration.routes().entrySet()) {
            String normalizedCaller = normalize(entry.getKey());
            RouteDefinition route = validateAndCreate(normalizedCaller, entry.getValue());

            if (validatedRoutes.put(normalizedCaller, route) != null) {
                throw new IllegalStateException(
                        "Duplicate caller-name after normalization: " + normalizedCaller);
            }
        }

        routes = Collections.unmodifiableMap(validatedRoutes);
        if (configuration.defaultRoute().isPresent()) {
            defaultRoute = validateAndCreate(
                    "default-route",
                    configuration.defaultRoute().get());
        } else {
            defaultRoute = null;
        }

        LOG.infof("Loaded %d caller routes. Default route configured: %s",
                routes.size(), defaultRoute != null);
    }

    public RouteSelection select(String callerName) {
        if (callerName == null || callerName.isBlank()) {
            throw new GatewayException(
                    400,
                    "MISSING_CALLER_NAME",
                    "The caller-name header is required");
        }

        String normalizedCaller = normalize(callerName);
        RouteDefinition route = routes.get(normalizedCaller);

        if (route != null) {
            return new RouteSelection(normalizedCaller, route, false);
        }

        if (defaultRoute != null) {
            LOG.infof("Using legacy fallback for caller-name '%s'", normalizedCaller);
            return new RouteSelection(normalizedCaller, defaultRoute, true);
        }

        throw new GatewayException(
                404,
                "ROUTE_NOT_FOUND",
                "No route is configured for caller-name '" + normalizedCaller + "'");
    }

    private RouteDefinition validateAndCreate(
            String routeName,
            StranglerConfiguration.Route configuredRoute) {

        URI baseUri = configuredRoute.baseUri();
        String scheme = baseUri.getScheme();

        if (scheme == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                || baseUri.getHost() == null
                || baseUri.getQuery() != null
                || baseUri.getFragment() != null) {
            throw invalid(routeName, "base-uri must be an absolute HTTP or HTTPS URI without query or fragment");
        }

        String path = configuredRoute.path();
        if (path == null
                || path.isBlank()
                || !path.startsWith("/")
                || path.contains("?")
                || path.contains("#")) {
            throw invalid(routeName, "path must start with '/' and must not contain query or fragment");
        }

        Duration timeout = configuredRoute.timeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw invalid(routeName, "timeout must be greater than zero");
        }

        return new RouteDefinition(routeName, baseUri, path, timeout);
    }

    private IllegalStateException invalid(String routeName, String reason) {
        return new IllegalStateException("Invalid route '" + routeName + "': " + reason);
    }

    private String normalize(String callerName) {
        return callerName.trim().toLowerCase(Locale.ROOT);
    }
}
