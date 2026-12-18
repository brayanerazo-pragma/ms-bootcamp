package com.example.resilient_api.infrastructure.entrypoints.mapper;

import com.example.resilient_api.application.config.MapStructConfig;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletionResult;
import com.example.resilient_api.domain.model.BootcampDetailsPage;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampDeletionResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampDetailResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampRequest;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampListItemResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampPageResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MapStructConfig.class)
public interface BootcampMapper {
    @Mapping(target = "id", ignore = true)
    Bootcamp toModel(BootcampRequest request);

    @Mapping(target = "fechaFin", expression = "java(bootcamp.fechaFin())")
    BootcampResponse toResponse(Bootcamp bootcamp);

    @Mapping(target = "fechaFin", expression = "java(bootcamp.fechaFin())")
    BootcampDetailResponse toDetailResponse(Bootcamp bootcamp);

    @Mapping(target = "id", source = "bootcamp.id")
    @Mapping(target = "nombre", source = "bootcamp.nombre")
    @Mapping(target = "descripcion", source = "bootcamp.descripcion")
    @Mapping(target = "fechaLanzamiento", source = "bootcamp.fechaLanzamiento")
    @Mapping(target = "duracionDias", source = "bootcamp.duracionDias")
    @Mapping(target = "fechaFin", expression = "java(item.bootcamp().fechaFin())")
    @Mapping(target = "horaInicio", source = "bootcamp.horaInicio")
    @Mapping(target = "horaFin", source = "bootcamp.horaFin")
    BootcampListItemResponse toListItem(BootcampDetailsPage.Item item);

    BootcampDeletionResponse toDeletionResponse(BootcampDeletionResult result);

    default BootcampPageResponse toPageResponse(BootcampDetailsPage page, BootcampListQuery query) {
        long totalPages = page.totalElements() / query.size()
                + (page.totalElements() % query.size() == 0 ? 0 : 1);
        String sortBy = query.sortBy() == BootcampListQuery.SortBy.NOMBRE ? "nombre" : "cantidadCapacidades";
        return new BootcampPageResponse(page.content().stream().map(this::toListItem).toList(),
                page.totalElements(), totalPages, query.page(), query.size(), sortBy, query.direction().name());
    }
}
