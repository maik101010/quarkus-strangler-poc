package com.example.strangler.api;

import org.jboss.logging.Logger;

import com.example.strangler.http.DestinationClient;
import com.example.strangler.http.DestinationResponse;
import com.example.strangler.routing.RouteRegistry;
import com.example.strangler.routing.RouteSelection;

import io.smallrye.common.annotation.Blocking;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("/data")
public final class DataGatewayResource {

    private static final Logger LOG = Logger.getLogger(DataGatewayResource.class);

    private final RouteRegistry routeRegistry;
    private final DestinationClient destinationClient;

    public DataGatewayResource(
            RouteRegistry routeRegistry,
            DestinationClient destinationClient) {
        this.routeRegistry = routeRegistry;
        this.destinationClient = destinationClient;
    }

    @GET
    @Blocking
    public Response getData(
            @HeaderParam("caller-name") String callerName,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @HeaderParam("X-Correlation-Id") String correlationId,
            @Context UriInfo uriInfo) {

        RouteSelection selection = routeRegistry.select(callerName);
        String rawQuery = uriInfo.getRequestUri().getRawQuery();

        LOG.infof("Routing caller=%s route=%s fallback=%s",
                selection.normalizedCaller(),
                selection.route().name(),
                selection.fallback());

        DestinationResponse destinationResponse = destinationClient.get(
                selection.route(),
                rawQuery,
                authorization,
                correlationId);

        Response.ResponseBuilder responseBuilder = Response.status(destinationResponse.status());

        if (destinationResponse.body() != null && destinationResponse.body().length > 0) {
            responseBuilder.entity(destinationResponse.body());
        }
        if (destinationResponse.contentType() != null) {
            responseBuilder.header(HttpHeaders.CONTENT_TYPE, destinationResponse.contentType());
        }
        if (destinationResponse.correlationId() != null
                && !destinationResponse.correlationId().isBlank()) {
            responseBuilder.header("X-Correlation-Id", destinationResponse.correlationId());
        }

        return responseBuilder.build();
    }
}
