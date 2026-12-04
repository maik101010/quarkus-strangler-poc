package com.example.strangler.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

public final class DestinationTestResource implements QuarkusTestResourceLifecycleManager {

    public static final AtomicReference<String> LAST_QUERY = new AtomicReference<>();
    public static final AtomicReference<String> LAST_AUTHORIZATION = new AtomicReference<>();
    public static final AtomicReference<String> LAST_CORRELATION_ID = new AtomicReference<>();

    private HttpServer serviceOne;
    private HttpServer serviceTwo;
    private HttpServer legacy;

    @Override
    public Map<String, String> start() {
        try {
            serviceOne = createServer();
            serviceOne.createContext("/data-a", new JsonHandler(200, "{\"source\":\"data-a\"}", 0));
            serviceOne.createContext("/functional", new JsonHandler(422, "{\"error\":\"invalid\"}", 0));
            serviceOne.start();

            serviceTwo = createServer();
            serviceTwo.createContext("/data-b", new QueryEchoHandler());
            serviceTwo.createContext("/slow", new JsonHandler(200, "{\"source\":\"slow\"}", 600));
            serviceTwo.start();

            legacy = createServer();
            legacy.createContext("/data", new JsonHandler(200, "{\"source\":\"legacy\"}", 0));
            legacy.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start destination test servers", exception);
        }

        Map<String, String> properties = new HashMap<>();
        properties.put("strangler.routes.caller-a.base-uri", baseUri(serviceOne));
        properties.put("strangler.routes.caller-a.path", "/data-a");
        properties.put("strangler.routes.caller-a.timeout", "2S");
        properties.put("strangler.routes.caller-b.base-uri", baseUri(serviceTwo));
        properties.put("strangler.routes.caller-b.path", "/data-b");
        properties.put("strangler.routes.caller-b.timeout", "2S");
        properties.put("strangler.routes.slow-caller.base-uri", baseUri(serviceTwo));
        properties.put("strangler.routes.slow-caller.path", "/slow");
        properties.put("strangler.routes.slow-caller.timeout", "200MS");
        properties.put("strangler.routes.functional.base-uri", baseUri(serviceOne));
        properties.put("strangler.routes.functional.path", "/functional");
        properties.put("strangler.routes.functional.timeout", "2S");
        properties.put("strangler.routes.unavailable.base-uri", "http://127.0.0.1:1");
        properties.put("strangler.routes.unavailable.path", "/data");
        properties.put("strangler.routes.unavailable.timeout", "500MS");
        properties.put("strangler.default-route.base-uri", baseUri(legacy));
        properties.put("strangler.default-route.path", "/data");
        properties.put("strangler.default-route.timeout", "2S");
        return properties;
    }

    @Override
    public void stop() {
        stopServer(serviceOne);
        stopServer(serviceTwo);
        stopServer(legacy);
    }

    private HttpServer createServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        return server;
    }

    private String baseUri(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private void stopServer(HttpServer server) {
        if (server != null) {
            server.stop(0);
        }
    }

    private static final class JsonHandler implements HttpHandler {

        private final int status;
        private final byte[] body;
        private final long delayMillis;

        private JsonHandler(int status, String body, long delayMillis) {
            this.status = status;
            this.body = body.getBytes(StandardCharsets.UTF_8);
            this.delayMillis = delayMillis;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            captureHeaders(exchange);

            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }

            sendJson(exchange, status, body);
        }
    }

    private static final class QueryEchoHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            captureHeaders(exchange);
            String query = exchange.getRequestURI().getRawQuery();
            LAST_QUERY.set(query);
            String json = "{\"query\":\"" + query + "\"}";
            sendJson(exchange, 200, json.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void captureHeaders(HttpExchange exchange) {
        LAST_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
        LAST_CORRELATION_ID.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
    }

    private static void sendJson(HttpExchange exchange, int status, byte[] body) throws IOException {
        String correlationId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        if (correlationId != null) {
            exchange.getResponseHeaders().set("X-Correlation-Id", correlationId);
        }
        exchange.sendResponseHeaders(status, body.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }
}
