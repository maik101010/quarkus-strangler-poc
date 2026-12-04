package com.example.strangler.http;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;

import org.jboss.logging.Logger;

import com.example.strangler.api.GatewayException;
import com.example.strangler.config.StranglerConfiguration;
import com.example.strangler.routing.RouteDefinition;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public final class DestinationClient {

    private static final Logger LOG = Logger.getLogger(DestinationClient.class);

    private final HttpClient httpClient;

    public DestinationClient(StranglerConfiguration configuration) {
        httpClient = HttpClient.newBuilder()
                .connectTimeout(configuration.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public DestinationResponse get(
            RouteDefinition route,
            String rawQuery,
            String authorization,
            String correlationId) {

        URI destination = route.destinationUri(rawQuery);
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(destination)
                .timeout(route.timeout())
                .GET();

        addHeaderIfPresent(requestBuilder, "Authorization", authorization);
        addHeaderIfPresent(requestBuilder, "X-Correlation-Id", correlationId);

        long startNanos = System.nanoTime();

        try {
            HttpResponse<byte[]> response = httpClient.send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofByteArray());

            long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
            LOG.infof("Destination route=%s uri=%s status=%d durationMs=%d",
                    route.name(), destination, response.statusCode(), elapsedMillis);

            String contentType = response.headers()
                    .firstValue("Content-Type")
                    .orElse(null);
            String responseCorrelationId = response.headers()
                    .firstValue("X-Correlation-Id")
                    .orElse(correlationId);

            return new DestinationResponse(
                    response.statusCode(),
                    response.body(),
                    contentType,
                    responseCorrelationId);
        } catch (HttpTimeoutException exception) {
            throw new GatewayException(
                    504,
                    "DESTINATION_TIMEOUT",
                    "Destination route '" + route.name() + "' exceeded its timeout",
                    exception);
        } catch (ConnectException exception) {
            throw unavailable(route, exception);
        } catch (IOException exception) {
            throw unavailable(route, exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GatewayException(
                    502,
                    "DESTINATION_INTERRUPTED",
                    "The call to destination route '" + route.name() + "' was interrupted",
                    exception);
        }
    }

    private GatewayException unavailable(RouteDefinition route, Exception cause) {
        return new GatewayException(
                502,
                "DESTINATION_UNAVAILABLE",
                "Destination route '" + route.name() + "' is unavailable",
                cause);
    }

    private void addHeaderIfPresent(
            HttpRequest.Builder requestBuilder,
            String name,
            String value) {

        if (value != null && !value.isBlank()) {
            requestBuilder.header(name, value);
        }
    }
}
