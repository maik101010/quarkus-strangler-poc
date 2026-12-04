package com.example.strangler.config;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "strangler")
public interface StranglerConfiguration {

    Map<String, Route> routes();

    Optional<Route> defaultRoute();

    @WithDefault("2S")
    Duration connectTimeout();

    interface Route {

        URI baseUri();

        String path();

        @WithDefault("3S")
        Duration timeout();
    }
}
