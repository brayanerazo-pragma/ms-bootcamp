package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampPage;
import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.entity.BootcampCapacityEntity;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.mapper.BootcampEntityMapper;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.repository.BootcampCapacityRepository;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.repository.BootcampRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Repository
@RequiredArgsConstructor
public class BootcampPersistenceAdapter implements BootcampPersistencePort {
    private final BootcampRepository bootcampRepository;
    private final BootcampCapacityRepository capacityRepository;
    private final BootcampEntityMapper mapper;
    private final DatabaseClient databaseClient;
    private final ReportOutboxAdapter reportOutbox;

    @Override
    public Mono<Boolean> existsByNombreIgnoreCase(String nombre) {
        return bootcampRepository.existsByNombreIgnoreCase(nombre);
    }

    @Override
    @Transactional
    public Mono<Bootcamp> save(Bootcamp bootcamp, List<Capacity> capacidades) {
        return bootcampRepository.save(mapper.toEntity(bootcamp))
                .flatMap(saved -> Flux.fromIterable(bootcamp.capacidadIds())
                        .concatMap(capacidadId -> capacityRepository.save(
                                new BootcampCapacityEntity(null, saved.getId(), capacidadId)))
                        .then(Mono.fromSupplier(() -> mapper.toModel(saved, bootcamp.capacidadIds()))))
                .flatMap(saved -> reportOutbox.enqueue(new BootcampReport(saved, capacidades))
                        .thenReturn(saved));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Bootcamp> findById(Long bootcampId) {
        return bootcampRepository.findById(bootcampId)
                .flatMap(entity -> capacityRepository.findByBootcampIdOrderByCapacidadId(bootcampId)
                        .map(BootcampCapacityEntity::getCapacidadId)
                        .collectList()
                        .map(ids -> mapper.toModel(entity, ids)));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<BootcampPage> findPage(BootcampListQuery query) {
        String orderColumn = query.sortBy() == BootcampListQuery.SortBy.NOMBRE
                ? "b.nombre" : "capacity_count";
        String sql = """
                SELECT b.id, b.nombre, b.descripcion, b.fecha_lanzamiento, b.duracion_dias, b.hora_inicio, b.hora_fin,
                       (SELECT COUNT(*) FROM bootcamp_capacidades c WHERE c.bootcamp_id = b.id) AS capacity_count
                FROM bootcamps b
                ORDER BY %s %s, b.id ASC
                LIMIT :limit OFFSET :offset
                """.formatted(orderColumn, query.direction().name());
        return bootcampRepository.count().flatMap(total -> databaseClient.sql(sql)
                .bind("limit", query.size())
                .bind("offset", (long) query.page() * query.size())
                .map((row, metadata) -> new Bootcamp(
                        row.get("id", Long.class), row.get("nombre", String.class),
                        row.get("descripcion", String.class), row.get("fecha_lanzamiento", LocalDate.class),
                        row.get("duracion_dias", Integer.class), row.get("hora_inicio", LocalTime.class),
                        row.get("hora_fin", LocalTime.class), List.of()))
                .all()
                .collectList()
                .flatMap(bootcamps -> attachCapacities(bootcamps)
                        .map(content -> new BootcampPage(content, total))));
    }

    private Mono<List<Bootcamp>> attachCapacities(List<Bootcamp> bootcamps) {
        if (bootcamps.isEmpty()) {
            return Mono.just(List.of());
        }
        String placeholders = IntStream.range(0, bootcamps.size())
                .mapToObj(index -> ":id" + index).collect(Collectors.joining(","));
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(
                "SELECT bootcamp_id, capacidad_id FROM bootcamp_capacidades WHERE bootcamp_id IN ("
                        + placeholders + ") ORDER BY bootcamp_id, capacidad_id");
        for (int i = 0; i < bootcamps.size(); i++) {
            spec = spec.bind("id" + i, bootcamps.get(i).id());
        }
        return spec.map((row, metadata) -> new CapacityLink(row.get("bootcamp_id", Long.class),
                        row.get("capacidad_id", Long.class)))
                .all().collectMultimap(CapacityLink::bootcampId, CapacityLink::capacityId)
                .map(links -> bootcamps.stream().map(bootcamp -> new Bootcamp(
                        bootcamp.id(), bootcamp.nombre(), bootcamp.descripcion(),
                        bootcamp.fechaLanzamiento(), bootcamp.duracionDias(), bootcamp.horaInicio(), bootcamp.horaFin(),
                        List.copyOf(links.getOrDefault(bootcamp.id(), List.of())))).toList());
    }

    private record CapacityLink(Long bootcampId, Long capacityId) {}

    @Override
    @Transactional
    public Mono<BootcampDeletion> delete(Long bootcampId, String operationKey) {
        return databaseClient.sql("SELECT id FROM bootcamps WHERE id = :id FOR UPDATE")
                .bind("id", bootcampId)
                .map((row, metadata) -> row.get("id", Long.class))
                .one()
                .flatMap(id -> findExclusiveCapacities(bootcampId))
                .flatMap(capacidadIds -> databaseClient.sql("DELETE FROM bootcamps WHERE id = :id")
                        .bind("id", bootcampId).then()
                        .then(savePending(new BootcampDeletion(bootcampId, operationKey, capacidadIds, false))));
    }

    /**
     * Bloquea todas las asociaciones de las capacidades del bootcamp para que otra eliminación
     * concurrente no considere compartida una capacidad que está a punto de quedar huérfana.
     */
    private Mono<List<Long>> findExclusiveCapacities(Long bootcampId) {
        return databaseClient.sql("""
                        SELECT capacidad_id, bootcamp_id FROM bootcamp_capacidades
                        WHERE capacidad_id IN (SELECT capacidad_id FROM bootcamp_capacidades WHERE bootcamp_id = :id)
                        ORDER BY capacidad_id, bootcamp_id
                        FOR UPDATE
                        """)
                .bind("id", bootcampId)
                .map((row, metadata) -> new CapacityLink(row.get("bootcamp_id", Long.class),
                        row.get("capacidad_id", Long.class)))
                .all()
                .collectMultimap(CapacityLink::capacityId, CapacityLink::bootcampId)
                .map(owners -> owners.entrySet().stream()
                        .filter(entry -> entry.getValue().stream().allMatch(bootcampId::equals))
                        .map(Map.Entry::getKey).sorted().toList());
    }

    private Mono<BootcampDeletion> savePending(BootcampDeletion deletion) {
        if (deletion.capacidadIds().isEmpty()) {
            return Mono.just(deletion);
        }
        return databaseClient.sql("""
                        INSERT INTO bootcamp_eliminaciones (bootcamp_id, operation_key, estado)
                        VALUES (:id, :key, 'PENDIENTE')
                        """)
                .bind("id", deletion.bootcampId()).bind("key", deletion.operationKey()).then()
                .thenMany(Flux.fromIterable(deletion.capacidadIds()).concatMap(capacidadId -> databaseClient.sql("""
                                INSERT INTO bootcamp_eliminacion_capacidades (bootcamp_id, capacidad_id)
                                VALUES (:id, :capacidadId)
                                """)
                        .bind("id", deletion.bootcampId()).bind("capacidadId", capacidadId).then()))
                .then(Mono.just(deletion));
    }

    @Override
    public Mono<BootcampDeletion> findDeletion(Long bootcampId) {
        return databaseClient.sql("""
                        SELECT e.operation_key, e.estado, c.capacidad_id
                        FROM bootcamp_eliminaciones e
                        JOIN bootcamp_eliminacion_capacidades c ON c.bootcamp_id = e.bootcamp_id
                        WHERE e.bootcamp_id = :id
                        ORDER BY c.capacidad_id
                        """)
                .bind("id", bootcampId)
                .map((row, metadata) -> new PendingRow(row.get("operation_key", String.class),
                        row.get("estado", String.class), row.get("capacidad_id", Long.class)))
                .all()
                .collectList()
                .filter(rows -> !rows.isEmpty())
                .map(rows -> new BootcampDeletion(bootcampId, rows.get(0).operationKey(),
                        rows.stream().map(PendingRow::capacidadId).toList(),
                        "REVISION".equals(rows.get(0).estado())));
    }

    @Override
    public Mono<Void> completeDeletion(Long bootcampId) {
        return databaseClient.sql("DELETE FROM bootcamp_eliminaciones WHERE bootcamp_id = :id")
                .bind("id", bootcampId).then();
    }

    @Override
    public Mono<Void> markDeletionInReview(Long bootcampId) {
        return databaseClient.sql("UPDATE bootcamp_eliminaciones SET estado = 'REVISION' WHERE bootcamp_id = :id")
                .bind("id", bootcampId).then();
    }

    private record PendingRow(String operationKey, String estado, Long capacidadId) {}
}
