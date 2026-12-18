package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampPage;
import reactor.core.publisher.Mono;

public interface BootcampPersistencePort {
    Mono<Boolean> existsByNombreIgnoreCase(String nombre);

    Mono<Bootcamp> save(Bootcamp bootcamp);

    Mono<Bootcamp> findById(Long bootcampId);

    Mono<BootcampPage> findPage(BootcampListQuery query);

    /**
     * Borra el bootcamp en una transacción local y, si tiene capacidades exclusivas,
     * guarda el pendiente con la clave indicada. Vacío si el bootcamp no existe.
     */
    Mono<BootcampDeletion> delete(Long bootcampId, String operationKey);

    Mono<BootcampDeletion> findDeletion(Long bootcampId);

    Mono<Void> completeDeletion(Long bootcampId);

    Mono<Void> markDeletionInReview(Long bootcampId);
}
