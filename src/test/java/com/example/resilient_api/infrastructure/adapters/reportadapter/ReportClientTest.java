package com.example.resilient_api.infrastructure.adapters.reportadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.CapacityGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportClientTest {
    private static final Bootcamp BOOTCAMP = new Bootcamp(42L, "Bootcamp Java", "Formación",
            LocalDate.of(2027, 1, 15), 30, LocalTime.of(8, 0), LocalTime.of(12, 0), List.of(2L, 1L));
    private static final List<Capacity> CAPACITIES = List.of(
            new Capacity(1L, "Backend", List.of(new Capacity.Technology(9L, "Java"))),
            new Capacity(2L, "Frontend", List.of(new Capacity.Technology(9L, "Java"),
                    new Capacity.Technology(10L, "Angular"))));

    private final CapacityGateway capacityGateway = mock(CapacityGateway.class);

    @Test
    void sendsAgreedPayloadWithCapacitiesInBootcampOrder() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        List<String> bodies = new CopyOnWriteArrayList<>();
        var client = client(recording(bodies, HttpStatus.CREATED), "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();

        assertThat(bodies).hasSize(1);
        assertThat(bodies.get(0))
                .contains("\"bootcampId\":\"42\"", "\"nombre\":\"Bootcamp Java\"", "\"descripcion\":\"Formación\"",
                        "\"fechaLanzamiento\":\"2027-01-15\"", "\"duracion\":30")
                .contains("\"capacidades\":[{\"id\":\"2\",\"nombre\":\"Frontend\"")
                .contains("{\"id\":\"10\",\"nombre\":\"Angular\"}");
    }

    @Test
    void retriesTransientServerErrorsAndThenSucceeds() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> Mono.just(response(calls.incrementAndGet() < 3
                ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CREATED)), "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();

        assertThat(calls).hasValue(3);
    }

    @Test
    void doesNotRetryClientErrorsAndNeverFails() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.BAD_REQUEST));
        }, "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();

        assertThat(calls).hasValue(1);
    }

    @Test
    void swallowsFailuresAfterLimitedRetries() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.INTERNAL_SERVER_ERROR));
        }, "http://reporte", Duration.ofSeconds(1));

        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();

        assertThat(calls).hasValue(3);
    }

    @Test
    void timesOutSlowReportServiceWithoutFailing() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        var client = client(request -> Mono.never(), "http://reporte", Duration.ofMillis(50));

        StepVerifier.create(client.send(BOOTCAMP)).expectComplete().verify(Duration.ofSeconds(5));
    }

    @Test
    void doesNotCallReportWhenCapacitiesCannotBeResolved() {
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.CREATED));
        }, "http://reporte", Duration.ofSeconds(1));

        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.error(new IllegalStateException("down")));
        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(List.of()));
        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();

        assertThat(calls).hasValue(0);
    }

    @Test
    void doesNothingWhenReportServiceIsNotConfigured() {
        var client = client(request -> Mono.error(new AssertionError("must not be called")), "", Duration.ofSeconds(1));

        StepVerifier.create(client.send(BOOTCAMP)).verifyComplete();
    }

    @Test
    void notifyReturnsImmediatelyWhileReportServiceIsStillSlow() {
        when(capacityGateway.findByIds(anyList())).thenReturn(Mono.just(CAPACITIES));
        AtomicInteger calls = new AtomicInteger();
        var client = client(request -> {
            calls.incrementAndGet();
            return Mono.just(response(HttpStatus.CREATED)).delayElement(Duration.ofSeconds(3));
        }, "http://reporte", Duration.ofSeconds(5));

        StepVerifier.create(client.notifyBootcampRegistered(BOOTCAMP))
                .expectComplete().verify(Duration.ofMillis(500));

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> assertThat(calls).hasValue(1));
    }

    private ReportClient client(org.springframework.web.reactive.function.client.ExchangeFunction exchange,
                                String baseUrl, Duration timeout) {
        return new ReportClient(WebClient.builder().exchangeFunction(exchange), capacityGateway, baseUrl, timeout);
    }

    private org.springframework.web.reactive.function.client.ExchangeFunction recording(List<String> bodies,
                                                                                         HttpStatus status) {
        return request -> {
            assertThat(request.method().name()).isEqualTo("POST");
            assertThat(request.url().getPath()).isEqualTo("/reportes/bootcamps");
            var mockRequest = new MockClientHttpRequest(request.method(), request.url());
            return request.writeTo(mockRequest, ExchangeStrategies.withDefaults())
                    .then(Mono.defer(mockRequest::getBodyAsString))
                    .doOnNext(bodies::add)
                    .thenReturn(response(status));
        };
    }

    private ClientResponse response(HttpStatus status) {
        return ClientResponse.create(status).build();
    }
}
