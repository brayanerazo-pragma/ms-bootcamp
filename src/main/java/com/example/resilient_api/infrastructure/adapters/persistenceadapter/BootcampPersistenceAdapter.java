package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.entity.BootcampCapacityEntity;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.mapper.BootcampEntityMapper;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.repository.BootcampCapacityRepository;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.repository.BootcampRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
@RequiredArgsConstructor
public class BootcampPersistenceAdapter implements BootcampPersistencePort {
    private final BootcampRepository bootcampRepository;
    private final BootcampCapacityRepository capacityRepository;
    private final BootcampEntityMapper mapper;

    @Override
    public Mono<Boolean> existsByNombreIgnoreCase(String nombre) {
        return bootcampRepository.existsByNombreIgnoreCase(nombre);
    }

    @Override
    @Transactional
    public Mono<Bootcamp> save(Bootcamp bootcamp) {
        return bootcampRepository.save(mapper.toEntity(bootcamp))
                .flatMap(saved -> Flux.fromIterable(bootcamp.capacidadIds())
                        .concatMap(capacidadId -> capacityRepository.save(
                                new BootcampCapacityEntity(null, saved.getId(), capacidadId)))
                        .then(Mono.fromSupplier(() -> mapper.toModel(saved, bootcamp.capacidadIds()))));
    }
}
