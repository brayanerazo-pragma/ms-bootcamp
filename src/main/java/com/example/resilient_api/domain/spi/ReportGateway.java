package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.Bootcamp;
import reactor.core.publisher.Mono;

public interface ReportGateway {
    /**
     * Avisa a ms-reporte de un bootcamp recien registrado. Programa el envio en segundo plano:
     * completa sin esperar a ms-reporte y nunca falla, aunque este lento o caido.
     */
    Mono<Void> notifyBootcampRegistered(Bootcamp bootcamp);
}
