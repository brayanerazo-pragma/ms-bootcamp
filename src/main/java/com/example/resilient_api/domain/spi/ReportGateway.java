package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.BootcampReport;
import reactor.core.publisher.Mono;

public interface ReportGateway {
    /** Falla si ms-reporte no confirma el reporte. */
    Mono<Void> send(BootcampReport report);
}
