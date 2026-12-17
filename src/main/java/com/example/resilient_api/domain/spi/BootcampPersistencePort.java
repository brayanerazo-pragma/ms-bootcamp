package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampPage;
import reactor.core.publisher.Mono;

public interface BootcampPersistencePort {
    Mono<Boolean> existsByNombreIgnoreCase(String nombre);

    Mono<Bootcamp> save(Bootcamp bootcamp);

    Mono<BootcampPage> findPage(BootcampListQuery query);
}
