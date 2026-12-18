package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampDeletionResult;
import com.example.resilient_api.domain.model.BootcampDetailsPage;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.domain.spi.CapacityGateway;
import com.example.resilient_api.domain.spi.ReportGateway;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class BootcampUseCase {
    private final BootcampPersistencePort persistencePort;
    private final Clock clock;
    private final CapacityGateway capacityGateway;
    private final ReportGateway reportGateway;

    public BootcampUseCase(BootcampPersistencePort persistencePort, Clock clock, CapacityGateway capacityGateway,
                           ReportGateway reportGateway) {
        this.persistencePort = persistencePort;
        this.clock = clock;
        this.capacityGateway = capacityGateway;
        this.reportGateway = reportGateway;
    }

    public Mono<Bootcamp> register(Bootcamp bootcamp) {
        return Mono.defer(() -> {
            Bootcamp validated = Bootcamp.validateForRegistration(bootcamp, LocalDate.now(clock));
            return persistencePort.existsByNombreIgnoreCase(validated.nombre())
                    .flatMap(exists -> Boolean.TRUE.equals(exists)
                            ? Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NAME_ALREADY_EXISTS))
                            : validateCapacitiesExist(validated.capacidadIds())
                                    .then(Mono.defer(() -> persistencePort.save(validated)))
                                    .flatMap(this::notifyReport));
        });
    }

    /** Cada capacidad debe existir en ms-capacidad; si ese servicio falla se propaga su error (503). */
    private Mono<Void> validateCapacitiesExist(List<Long> ids) {
        return capacityGateway.findByIds(ids).flatMap(found -> {
            Set<Long> existing = found.stream().map(Capacity::id).collect(Collectors.toSet());
            return existing.containsAll(ids)
                    ? Mono.<Void>empty()
                    : Mono.error(new BusinessException(TechnicalMessage.CAPACITY_NOT_FOUND));
        });
    }

    /** El aviso a ms-reporte es de mejor esfuerzo: nunca cambia el resultado del registro. */
    private Mono<Bootcamp> notifyReport(Bootcamp saved) {
        return reportGateway.notifyBootcampRegistered(saved)
                .onErrorResume(error -> Mono.empty())
                .thenReturn(saved);
    }

    public Mono<Bootcamp> findById(Long bootcampId) {
        return persistencePort.findById(bootcampId)
                .switchIfEmpty(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NOT_FOUND)));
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

    /**
     * Borra el bootcamp localmente y luego pide a ms-capacidad borrar sus capacidades exclusivas.
     * Si quedó un pendiente de un intento anterior, lo retoma con la misma clave e IDs.
     */
    public Mono<BootcampDeletionResult> delete(Long bootcampId) {
        return persistencePort.findDeletion(bootcampId)
                .switchIfEmpty(Mono.defer(() -> persistencePort.delete(bootcampId, UUID.randomUUID().toString())))
                // Otra solicitud concurrente pudo borrarlo y dejar el pendiente.
                .switchIfEmpty(Mono.defer(() -> persistencePort.findDeletion(bootcampId)))
                .switchIfEmpty(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NOT_FOUND)))
                .flatMap(this::deleteExclusiveCapacities);
    }

    private Mono<BootcampDeletionResult> deleteExclusiveCapacities(BootcampDeletion deletion) {
        Long bootcampId = deletion.bootcampId();
        if (deletion.inReview()) {
            return Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_DELETION_IN_REVIEW));
        }
        if (deletion.capacidadIds().isEmpty()) {
            return Mono.just(new BootcampDeletionResult(bootcampId, false, List.of()));
        }
        return capacityGateway.deleteCapacities(deletion.operationKey(), deletion.capacidadIds())
                .flatMap(reply -> switch (reply.outcome()) {
                    case COMPLETED -> persistencePort.completeDeletion(bootcampId)
                            .thenReturn(new BootcampDeletionResult(bootcampId, false, reply.capacidades()));
                    case PENDING -> Mono.just(new BootcampDeletionResult(bootcampId, true, reply.capacidades()));
                    case CONFLICT -> persistencePort.markDeletionInReview(bootcampId)
                            .then(Mono.<BootcampDeletionResult>error(new BusinessException(TechnicalMessage.BOOTCAMP_DELETION_IN_REVIEW)));
                });
    }
}
