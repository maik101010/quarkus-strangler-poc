package com.example.strangler.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.example.strangler.support.DestinationTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
@QuarkusTestResource(DestinationTestResource.class)
class DataGatewayResourceTest {

    @Test
    void routesNormalizedCallerToConfiguredDestination() {
        given()
                .header("caller-name", "  CALLER-A  ")
                .when()
                .get("/data")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("source", equalTo("data-a"));
    }

    @Test
    void propagatesQueryAndAllowedHeaders() {
        given()
                .header("caller-name", "caller-b")
                .header("Authorization", "Bearer test-token")
                .header("X-Correlation-Id", "abc-123")
                .queryParam("id", "10")
                .queryParam("tipo", "A")
                .when()
                .get("/data")
                .then()
                .statusCode(200)
                .header("X-Correlation-Id", "abc-123");

        assertEquals("id=10&tipo=A", DestinationTestResource.LAST_QUERY.get());
        assertEquals("Bearer test-token", DestinationTestResource.LAST_AUTHORIZATION.get());
        assertEquals("abc-123", DestinationTestResource.LAST_CORRELATION_ID.get());
    }

    @Test
    void usesLegacyFallbackForUnknownCaller() {
        given()
                .header("caller-name", "unknown-caller")
                .when()
                .get("/data")
                .then()
                .statusCode(200)
                .body("source", equalTo("legacy"));
    }

    @Test
    void rejectsMissingCallerHeader() {
        given()
                .when()
                .get("/data")
                .then()
                .statusCode(400)
                .body("code", equalTo("MISSING_CALLER_NAME"));
    }

    @Test
    void propagatesFunctionalDestinationError() {
        given()
                .header("caller-name", "functional")
                .when()
                .get("/data")
                .then()
                .statusCode(422)
                .body("error", equalTo("invalid"));
    }

    @Test
    void mapsDestinationTimeoutToGatewayTimeout() {
        given()
                .header("caller-name", "slow-caller")
                .when()
                .get("/data")
                .then()
                .statusCode(504)
                .body("code", equalTo("DESTINATION_TIMEOUT"));
    }

    @Test
    void mapsConnectionFailureToBadGateway() {
        given()
                .header("caller-name", "Unavailable")
                .when()
                .get("/data")
                .then()
                .statusCode(502)
                .body("code", equalTo("DESTINATION_UNAVAILABLE"));
    }
}
