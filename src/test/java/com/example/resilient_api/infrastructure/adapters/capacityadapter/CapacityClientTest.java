package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.TechnicalException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

class CapacityClientTest {
    @Test
    void mapsResponseAndSendsRole() {
        var builder = WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/capacidades/por-ids");
            assertThat(request.headers().getFirst("X-Role")).isEqualTo("ADMIN");
            return Mono.just(json(HttpStatus.OK, """
                    [{"id":1,"nombre":"Backend","tecnologias":[{"id":2,"nombre":"Java"}]}]
                    """));
        });
        StepVerifier.create(client(builder, Duration.ofSeconds(1)).findByIds(List.of(1L)))
                .assertNext(items -> {
                    assertThat(items).hasSize(1);
                    assertThat(items.get(0).nombre()).isEqualTo("Backend");
                    assertThat(items.get(0).tecnologias().get(0).nombre()).isEqualTo("Java");
                }).verifyComplete();
    }

    @Test
    void batchesMoreThanOneHundredIds() {
        AtomicInteger calls = new AtomicInteger();
        List<String> bodies = new ArrayList<>();
        var builder = WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();
            var mockRequest = new MockClientHttpRequest(request.method(), request.url());
            return request.writeTo(mockRequest, ExchangeStrategies.withDefaults())
                    .then(Mono.defer(mockRequest::getBodyAsString))
                    .doOnNext(bodies::add)
                    .thenReturn(json(HttpStatus.OK, "[]"));
        });
        StepVerifier.create(client(builder, Duration.ofSeconds(1))
                        .findByIds(LongStream.rangeClosed(1, 250).boxed().toList()))
                .expectNext(List.of()).verifyComplete();
        assertThat(calls).hasValue(3);
        assertThat(bodies.get(0)).startsWith("{\"ids\":[1,2,3,").endsWith(",100]}");
        assertThat(bodies.get(1)).startsWith("{\"ids\":[101,102,").endsWith(",200]}");
        assertThat(bodies.get(2)).startsWith("{\"ids\":[201,202,").endsWith(",250]}");
    }

    @Test
    void retriesServerErrorsAndReturnsControlledFailure() {
        AtomicInteger calls = new AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();
            return Mono.just(json(HttpStatus.SERVICE_UNAVAILABLE, "internal detail"));
        });
        StepVerifier.create(client(builder, Duration.ofSeconds(1)).findByIds(List.of(1L)))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(TechnicalException.class);
                    assertThat(((TechnicalException) error).getTechnicalMessage())
                            .isEqualTo(TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE);
                }).verify(Duration.ofSeconds(10));
        assertThat(calls).hasValue(3);
    }

    @Test
    void retriesTimeouts() {
        AtomicInteger calls = new AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();
            return Mono.never();
        });
        StepVerifier.create(client(builder, Duration.ofMillis(20)).findByIds(List.of(1L)))
                .expectError(TechnicalException.class).verify(Duration.ofSeconds(10));
        assertThat(calls).hasValue(3);
    }

    @Test
    void retriesTransientFailureThenReturnsResult() {
        AtomicInteger calls = new AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                calls.incrementAndGet() == 1
                        ? json(HttpStatus.SERVICE_UNAVAILABLE, "unavailable")
                        : json(HttpStatus.OK, "[]")));
        StepVerifier.create(client(builder, Duration.ofSeconds(1)).findByIds(List.of(1L)))
                .expectNext(List.of()).verifyComplete();
        assertThat(calls).hasValue(2);
    }

    @Test
    void reportsMissingServiceConfigurationWithoutCallingNetwork() {
        var client = new CapacityClient(WebClient.builder(), new CapacityClientMapperImpl(), "", Duration.ofSeconds(1));
        StepVerifier.create(client.findByIds(List.of(1L))).expectError(TechnicalException.class).verify();
    }

    private CapacityClient client(WebClient.Builder builder, Duration timeout) {
        return new CapacityClient(builder, new CapacityClientMapperImpl(), "http://localhost:8082", timeout);
    }

    private ClientResponse json(HttpStatus status, String body) {
        return ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(body).build();
    }
}
