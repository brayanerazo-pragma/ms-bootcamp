package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.spi.ReportOutboxPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
@RequiredArgsConstructor
public class ReportOutboxAdapter implements ReportOutboxPort {
    private final DatabaseClient databaseClient;
    private final ObjectMapper objectMapper;

    /** Debe ejecutarse dentro de la transaccion que guarda el bootcamp. */
    Mono<Void> enqueue(BootcampReport report) {
        return Mono.fromCallable(() -> objectMapper.writeValueAsString(report))
                .flatMap(payload -> databaseClient.sql(
                                "REPLACE INTO reportes_pendientes (bootcamp_id, payload) VALUES (:id, :payload)")
                        .bind("id", report.bootcamp().id())
                        .bind("payload", payload)
                        .then());
    }

    @Override
    public Flux<BootcampReport> findDue(int limit) {
        return databaseClient.sql("""
                        SELECT payload FROM reportes_pendientes
                        WHERE proximo_intento <= CURRENT_TIMESTAMP(3)
                        ORDER BY proximo_intento, bootcamp_id LIMIT :limit
                        """)
                .bind("limit", limit)
                .map((row, metadata) -> row.get("payload", String.class))
                .all()
                .collectList()
                .flatMapMany(Flux::fromIterable)
                .concatMap(this::read);
    }

    @Override
    public Mono<Void> markDelivered(Long bootcampId) {
        return databaseClient.sql("DELETE FROM reportes_pendientes WHERE bootcamp_id = :id")
                .bind("id", bootcampId)
                .then();
    }

    @Override
    public Mono<Void> markFailed(Long bootcampId) {
        // MySQL asigna de izquierda a derecha: la espera usa el contador ya incrementado (maximo 15 s).
        return databaseClient.sql("""
                        UPDATE reportes_pendientes
                        SET intentos = intentos + 1,
                            proximo_intento = TIMESTAMPADD(SECOND, LEAST(intentos * 2, 15), CURRENT_TIMESTAMP(3))
                        WHERE bootcamp_id = :id
                        """)
                .bind("id", bootcampId)
                .then();
    }

    private Mono<BootcampReport> read(String payload) {
        try {
            return Mono.just(objectMapper.readValue(payload, BootcampReport.class));
        } catch (JsonProcessingException e) {
            return Mono.error(e);
        }
    }
}
