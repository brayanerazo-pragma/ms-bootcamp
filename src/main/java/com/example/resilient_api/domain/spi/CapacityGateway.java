package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.model.CapacityDeletionReply;
import reactor.core.publisher.Mono;

import java.util.List;

public interface CapacityGateway {
    Mono<List<Capacity>> findByIds(List<Long> ids);

    /** Nunca falla por indisponibilidad: en ese caso responde PENDING. */
    Mono<CapacityDeletionReply> deleteCapacities(String operationKey, List<Long> ids);
}
