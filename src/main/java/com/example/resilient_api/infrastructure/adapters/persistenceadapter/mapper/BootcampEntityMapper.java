package com.example.resilient_api.infrastructure.adapters.persistenceadapter.mapper;

import com.example.resilient_api.application.config.MapStructConfig;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.infrastructure.adapters.persistenceadapter.entity.BootcampEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MapStructConfig.class)
public interface BootcampEntityMapper {
    @Mapping(target = "id", ignore = true)
    BootcampEntity toEntity(Bootcamp bootcamp);

    @Mapping(source = "entity.id", target = "id")
    @Mapping(source = "entity.nombre", target = "nombre")
    @Mapping(source = "entity.descripcion", target = "descripcion")
    @Mapping(source = "entity.fechaLanzamiento", target = "fechaLanzamiento")
    @Mapping(source = "entity.duracionDias", target = "duracionDias")
    @Mapping(source = "entity.horaInicio", target = "horaInicio")
    @Mapping(source = "entity.horaFin", target = "horaFin")
    @Mapping(source = "capacidadIds", target = "capacidadIds")
    Bootcamp toModel(BootcampEntity entity, List<Long> capacidadIds);
}
