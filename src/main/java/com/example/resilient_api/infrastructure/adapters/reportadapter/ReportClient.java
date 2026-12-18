package com.example.resilient_api.infrastructure.adapters.reportadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.CapacityGateway;
import com.example.resilient_api.domain.spi.ReportGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
public class ReportClient implements ReportGateway {
    private final WebClient client;
    private final CapacityGateway capacityGateway;
    private final Duration timeout;
    private final boolean configured;

    public ReportClient(WebClient.Builder builder, CapacityGateway capacityGateway,
                        @Value("${report-service.base-url:}") String baseUrl,
                        @Value("${report-service.timeout:2s}") Duration timeout) {
        this.client = baseUrl.isBlank() ? builder.build() : builder.baseUrl(baseUrl).build();
        this.capacityGateway = capacityGateway;
        this.timeout = timeout;
        this.configured = !baseUrl.isBlank();
    }

    @Override
    public Mono<Void> notifyBootcampRegistered(Bootcamp bootcamp) {
        // Envio en segundo plano (HU-008): el registro no espera a ms-reporte ni depende de su resultado.
        return Mono.fromRunnable(() -> send(bootcamp)
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe(null, error -> log.warn("Report notification for bootcamp {} failed unexpectedly: {}",
                        bootcamp.id(), error.getClass().getName())));
    }

    Mono<Void> send(Bootcamp bootcamp) {
        if (!configured) {
            log.warn("REPORT_SERVICE_BASE_URL is not configured; bootcamp {} is not reported", bootcamp.id());
            return Mono.empty();
        }
        return capacityGateway.findByIds(bootcamp.capacidadIds())
                .flatMap(capacities -> {
                    List<ReportRequest.CapacityDto> ordered = order(bootcamp.capacidadIds(), capacities);
                    if (ordered.isEmpty()) {
                        log.warn("Bootcamp {} has no resolvable capacities; it is not reported", bootcamp.id());
                        return Mono.<Void>empty();
                    }
                    return post(new ReportRequest(String.valueOf(bootcamp.id()), bootcamp.nombre(),
                            bootcamp.descripcion(), bootcamp.fechaLanzamiento().toString(),
                            bootcamp.duracionDias(), ordered));
                })
                .onErrorResume(error -> {
                    log.warn("Bootcamp {} could not be reported: {}", bootcamp.id(), error.getClass().getName());
                    return Mono.empty();
                });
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

    private static List<ReportRequest.CapacityDto> order(List<Long> ids, List<Capacity> capacities) {
        Map<Long, Capacity> byId = capacities.stream()
                .collect(Collectors.toMap(Capacity::id, Function.identity(), (first, second) -> first));
        return ids.stream().filter(byId::containsKey).map(byId::get)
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
