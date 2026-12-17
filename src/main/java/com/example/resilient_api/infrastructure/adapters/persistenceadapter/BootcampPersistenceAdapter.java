package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampPage;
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
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Repository
@RequiredArgsConstructor
public class BootcampPersistenceAdapter implements BootcampPersistencePort {
    private final BootcampRepository bootcampRepository;
    private final BootcampCapacityRepository capacityRepository;
    private final BootcampEntityMapper mapper;
    private final DatabaseClient databaseClient;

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

    @Override
    @Transactional(readOnly = true)
    public Mono<BootcampPage> findPage(BootcampListQuery query) {
        String orderColumn = query.sortBy() == BootcampListQuery.SortBy.NOMBRE
                ? "b.nombre" : "capacity_count";
        String sql = """
                SELECT b.id, b.nombre, b.descripcion, b.fecha_lanzamiento, b.duracion_dias,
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
                        row.get("duracion_dias", Integer.class), List.of()))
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
                        bootcamp.fechaLanzamiento(), bootcamp.duracionDias(),
                        List.copyOf(links.getOrDefault(bootcamp.id(), List.of())))).toList());
    }

    private record CapacityLink(Long bootcampId, Long capacityId) {}
}
