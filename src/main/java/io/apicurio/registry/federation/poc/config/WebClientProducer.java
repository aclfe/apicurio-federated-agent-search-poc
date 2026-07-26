package io.apicurio.registry.federation.poc.config;

import io.vertx.core.Vertx;
import io.vertx.ext.web.client.WebClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Produces the shared Vert.x {@link WebClient} used to reach peers. This mirrors the client wiring
 * behind the registry's existing {@code HttpClientService}, so the fan-out path exercises the same
 * transport the real feature would build on.
 */
@ApplicationScoped
public class WebClientProducer {

    @Inject
    Vertx vertx;

    @Produces
    @ApplicationScoped
    public WebClient webClient() {
        return WebClient.create(vertx);
    }
}
