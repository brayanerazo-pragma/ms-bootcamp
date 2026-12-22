package com.example.resilient_api.infrastructure.adapters.reportadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.model.Capacity;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ReportClientTest {
    private static final BootcampReport REPORT = new BootcampReport(
            new Bootcamp(42L, "Bootcamp Java", "Formación", LocalDate.of(2027, 1, 15), 30,
                    LocalTime.of(8, 0), LocalTime.of(12, 0), List.of(2L, 1L)),
            List.of(new Capacity(2L, "Frontend", List.of(new Capacity.Technology(9L, "Java"),
                            new Capacity.Technology(10L, "Angular"))),
                    new Capacity(1L, "Backend", List.of(new Capacity.Technology(9L, "Java")))));

    @Test
    void sendsAgreedPayloadWithCapacitiesInBootcampOrder() {
        List<String> bodies = new CopyOnWriteArrayList<>();
        var client = client(recording(bodies), "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(REPORT)).verifyComplete();

        assertThat(bodies).hasSize(1);
        assertThat(bodies.get(0))
                .contains("\"bootcampId\":\"42\"", "\"nombre\":\"Bootcamp Java\"", "\"descripcion\":\"Formación\"",
                        "\"fechaLanzamiento\":\"2027-01-15\"", "\"duracion\":30")
                .contains("\"capacidades\":[{\"id\":\"2\",\"nombre\":\"Frontend\"")
                .contains("{\"id\":\"10\",\"nombre\":\"Angular\"}");
    }

    @Test
    void retriesTransientServerErrorsAndThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> Mono.just(response(calls.incrementAndGet() < 3
                ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CREATED)), "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(REPORT)).verifyComplete();

        assertThat(calls).hasValue(3);
    }

    @Test
    void failsWithoutRetryingOnClientErrors() {
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.BAD_REQUEST));
        }, "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(REPORT)).expectError(WebClientResponseException.class).verify();

        assertThat(calls).hasValue(1);
    }

    @Test
    void propagatesFailureAfterLimitedRetries() {
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.INTERNAL_SERVER_ERROR));
        }, "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(REPORT)).expectError(WebClientResponseException.class).verify();

        assertThat(calls).hasValue(3);
    }

    @Test
    void timesOutSlowReportService() {
        var client = client(request -> Mono.never(), "http://reporte", Duration.ofMillis(50));

        StepVerifier.create(client.send(REPORT)).expectError(TimeoutException.class).verify(Duration.ofSeconds(5));
    }

    @Test
    void failsWithoutCallingWhenReportServiceIsNotConfigured() {
        var client = client(request -> Mono.error(new AssertionError("must not be called")), "", Duration.ofSeconds(1));

        StepVerifier.create(client.send(REPORT)).expectError(IllegalStateException.class).verify();
    }

    private ReportClient client(ExchangeFunction exchange, String baseUrl, Duration timeout) {
        return new ReportClient(WebClient.builder().exchangeFunction(exchange), baseUrl, timeout);
    }

    private ExchangeFunction recording(List<String> bodies) {
        return request -> {
            assertThat(request.method().name()).isEqualTo("POST");
            assertThat(request.url().getPath()).isEqualTo("/reportes/bootcamps");
            var mockRequest = new MockClientHttpRequest(request.method(), request.url());
            return request.writeTo(mockRequest, ExchangeStrategies.withDefaults())
                    .then(Mono.defer(mockRequest::getBodyAsString))
                    .doOnNext(bodies::add)
                    .thenReturn(response(HttpStatus.CREATED));
        };
    }

    private ClientResponse response(HttpStatus status) {
        return ClientResponse.create(status).build();
    }
}
