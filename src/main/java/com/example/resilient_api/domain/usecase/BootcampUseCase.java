package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDetailsPage;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.domain.spi.CapacityGateway;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class BootcampUseCase {
    private final BootcampPersistencePort persistencePort;
    private final Clock clock;
    private final CapacityGateway capacityGateway;

    public BootcampUseCase(BootcampPersistencePort persistencePort, Clock clock, CapacityGateway capacityGateway) {
        this.persistencePort = persistencePort;
        this.clock = clock;
        this.capacityGateway = capacityGateway;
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

    public Mono<BootcampDetailsPage> list(BootcampListQuery query) {
        return persistencePort.findPage(query).flatMap(page -> {
            List<Long> ids = page.content().stream().flatMap(item -> item.capacidadIds().stream())
                    .distinct().toList();
            Mono<List<Capacity>> capacities = ids.isEmpty()
                    ? Mono.just(List.of()) : capacityGateway.findByIds(ids);
            return capacities.map(found -> {
                Map<Long, Capacity> byId = found.stream().collect(
                        Collectors.toMap(Capacity::id, Function.identity()));
                return new BootcampDetailsPage(page.content().stream().map(bootcamp ->
                        new BootcampDetailsPage.Item(bootcamp, bootcamp.capacidadIds().stream()
                                .filter(byId::containsKey).map(byId::get).toList())).toList(),
                        page.totalElements());
            });
        });
    }
}
