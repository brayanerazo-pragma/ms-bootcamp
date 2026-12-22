package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.BootcampReport;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Reportes guardados junto con el bootcamp que todavia no confirmo ms-reporte. */
public interface ReportOutboxPort {
    Flux<BootcampReport> findDue(int limit);

    Mono<Void> markDelivered(Long bootcampId);

    /** Aplaza el siguiente intento. */
    Mono<Void> markFailed(Long bootcampId);
}
