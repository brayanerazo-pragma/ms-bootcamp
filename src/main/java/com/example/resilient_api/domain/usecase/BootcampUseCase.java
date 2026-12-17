package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;

public class BootcampUseCase {
    private final BootcampPersistencePort persistencePort;
    private final Clock clock;

    public BootcampUseCase(BootcampPersistencePort persistencePort, Clock clock) {
        this.persistencePort = persistencePort;
        this.clock = clock;
    }

    public Mono<Bootcamp> register(Bootcamp bootcamp) {
        return Mono.defer(() -> {
            Bootcamp validated = Bootcamp.validateForRegistration(bootcamp, LocalDate.now(clock));
            return persistencePort.existsByNombreIgnoreCase(validated.nombre())
                    .flatMap(exists -> Boolean.TRUE.equals(exists)
                            ? Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NAME_ALREADY_EXISTS))
                            : persistencePort.save(validated));
        });
    }
}
