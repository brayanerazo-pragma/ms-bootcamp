package com.example.resilient_api.infrastructure.adapters.reportadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.ReportGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
public class ReportClient implements ReportGateway {
    private final WebClient client;
    private final Duration timeout;
    private final boolean configured;

    public ReportClient(WebClient.Builder builder,
                        @Value("${report-service.base-url:}") String baseUrl,
                        @Value("${report-service.timeout:2s}") Duration timeout) {
        this.client = baseUrl.isBlank() ? builder.build() : builder.baseUrl(baseUrl).build();
        this.timeout = timeout;
        this.configured = !baseUrl.isBlank();
    }

    @Override
    public Mono<Void> send(BootcampReport report) {
        Bootcamp bootcamp = report.bootcamp();
        if (!configured) {
            log.warn("REPORT_SERVICE_BASE_URL is not configured; report of bootcamp {} stays pending", bootcamp.id());
            return Mono.error(new IllegalStateException("REPORT_SERVICE_BASE_URL is not configured"));
        }
        return post(new ReportRequest(String.valueOf(bootcamp.id()), bootcamp.nombre(), bootcamp.descripcion(),
                bootcamp.fechaLanzamiento().toString(), bootcamp.duracionDias(), toDtos(report.capacidades())))
                .doOnError(error -> log.warn("Bootcamp {} could not be reported, it stays pending: {}",
                        bootcamp.id(), error.getClass().getName()));
    }

    private Mono<Void> post(ReportRequest request) {
        return client.post().uri("/reportes/bootcamps")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve().toBodilessEntity()
                .timeout(timeout)
                // ms-reporte es idempotente por bootcampId, asi que reintentar es seguro.
                .retryWhen(Retry.backoff(2, Duration.ofMillis(200))
                        .filter(this::isTransient)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .then();
    }

    private static List<ReportRequest.CapacityDto> toDtos(List<Capacity> capacities) {
        return capacities.stream()
                .map(capacity -> new ReportRequest.CapacityDto(String.valueOf(capacity.id()), capacity.nombre(),
                        capacity.tecnologias().stream()
                                .map(tech -> new ReportRequest.TechnologyDto(String.valueOf(tech.id()), tech.nombre()))
                                .toList()))
                .toList();
    }

    private boolean isTransient(Throwable error) {
        return error instanceof TimeoutException || error instanceof WebClientRequestException
                || error instanceof WebClientResponseException response && response.getStatusCode().is5xxServerError();
    }

    record ReportRequest(String bootcampId, String nombre, String descripcion, String fechaLanzamiento,
                         Integer duracion, List<CapacityDto> capacidades) {
        record CapacityDto(String id, String nombre, List<TechnologyDto> tecnologias) {}

        record TechnologyDto(String id, String nombre) {}
    }
}
