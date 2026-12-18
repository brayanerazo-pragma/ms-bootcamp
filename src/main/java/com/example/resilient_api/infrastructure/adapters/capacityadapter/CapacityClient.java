package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.TechnicalException;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.model.CapacityDeletionReply;
import com.example.resilient_api.domain.spi.CapacityGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
public class CapacityClient implements CapacityGateway {
    private final WebClient client;
    private final CapacityClientMapper mapper;
    private final Duration timeout;
    private final boolean configured;

    public CapacityClient(WebClient.Builder builder, CapacityClientMapper mapper,
                          @Value("${capacity-service.base-url}") String baseUrl,
                          @Value("${capacity-service.timeout:2s}") Duration timeout) {
        this.client = builder.baseUrl(baseUrl).build();
        this.mapper = mapper;
        this.timeout = timeout;
        this.configured = !baseUrl.isBlank();
    }

    @Override
    public Mono<List<Capacity>> findByIds(List<Long> ids) {
        if (!configured) {
            log.warn("CAPACITY_SERVICE_BASE_URL is not configured");
            return Mono.error(new TechnicalException(
                    new IllegalStateException("CAPACITY_SERVICE_BASE_URL is not configured"),
                    TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE));
        }
        return Flux.fromIterable(ids).buffer(100)
                .concatMap(batch -> findBatch(batch).flatMapMany(Flux::fromIterable)).collectList();
    }

    private Mono<List<Capacity>> findBatch(List<Long> ids) {
        return client.post().uri("/capacidades/por-ids")
                .header("X-Role", "ADMIN")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new IdsRequest(ids))
                .retrieve().bodyToMono(new ParameterizedTypeReference<List<CapacityClientDto>>() {})
                .switchIfEmpty(Mono.error(new IllegalStateException("Empty capacity service response")))
                .timeout(timeout)
                .retryWhen(Retry.backoff(2, Duration.ofMillis(200))
                        .filter(this::isTransient)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .map(responses -> responses.stream().map(mapper::toModel).toList())
                .onErrorMap(error -> new TechnicalException(error, TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE));
    }

    @Override
    public Mono<CapacityDeletionReply> deleteCapacities(String operationKey, List<Long> ids) {
        if (!configured) {
            log.warn("CAPACITY_SERVICE_BASE_URL is not configured; capacity deletion stays pending");
            return Mono.just(CapacityDeletionReply.pending(ids));
        }
        return client.post().uri("/capacidades/eliminaciones")
                .header("X-Role", "ADMIN")
                .header("Idempotency-Key", operationKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new IdsRequest(ids))
                .exchangeToMono(response -> toDeletionReply(response, operationKey, ids))
                .timeout(timeout)
                .retryWhen(Retry.backoff(2, Duration.ofMillis(200))
                        .filter(this::isTransient)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .onErrorResume(error -> {
                    log.warn("Capacity deletion {} stays pending: {}", operationKey, error.getClass().getName());
                    return Mono.just(CapacityDeletionReply.pending(ids));
                });
    }

    private Mono<CapacityDeletionReply> toDeletionReply(ClientResponse response, String operationKey, List<Long> ids) {
        return switch (response.statusCode().value()) {
            case 200 -> readDeletionBody(response, operationKey, ids, false);
            case 202 -> readDeletionBody(response, operationKey, ids, true);
            default -> response.statusCode().is4xxClientError()
                    ? response.releaseBody().thenReturn(
                            new CapacityDeletionReply(CapacityDeletionReply.Outcome.CONFLICT, List.of()))
                    : response.createError();
        };
    }

    private Mono<CapacityDeletionReply> readDeletionBody(ClientResponse response, String operationKey,
                                                         List<Long> ids, boolean pending) {
        return response.bodyToMono(CapacityDeletionClientDto.class)
                .switchIfEmpty(Mono.error(new IllegalStateException("Empty capacity deletion response")))
                .map(body -> {
                    if (!validDeletionBody(body, operationKey, ids, pending)) {
                        throw new IllegalStateException("Invalid capacity deletion response");
                    }
                    return new CapacityDeletionReply(pending ? CapacityDeletionReply.Outcome.PENDING
                            : CapacityDeletionReply.Outcome.COMPLETED,
                            body.results().stream().map(mapper::toModel).toList());
                });
    }

    private boolean validDeletionBody(CapacityDeletionClientDto body, String operationKey,
                                      List<Long> ids, boolean pending) {
        if (!operationKey.equals(body.operationId()) || body.pending() == null || body.pending() != pending
                || body.results() == null || body.results().size() != ids.size()) {
            return false;
        }
        List<String> statuses = pending ? List.of("ELIMINADA", "INEXISTENTE", "PENDIENTE")
                : List.of("ELIMINADA", "INEXISTENTE");
        return body.results().stream().allMatch(item -> item != null && item.id() != null
                        && item.status() != null && statuses.contains(item.status()))
                && body.results().stream().map(CapacityDeletionClientDto.ResultDto::id).distinct().sorted().toList()
                .equals(ids.stream().distinct().sorted().toList());
    }

    private boolean isTransient(Throwable error) {
        return error instanceof TimeoutException || error instanceof WebClientRequestException
                || error instanceof WebClientResponseException response && response.getStatusCode().is5xxServerError();
    }

    private record IdsRequest(List<Long> ids) {}
}
