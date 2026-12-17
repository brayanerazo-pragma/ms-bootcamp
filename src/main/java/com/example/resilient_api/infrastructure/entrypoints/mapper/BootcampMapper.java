package com.example.resilient_api.infrastructure.entrypoints.mapper;

import com.example.resilient_api.application.config.MapStructConfig;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampRequest;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MapStructConfig.class)
public interface BootcampMapper {
    @Mapping(target = "id", ignore = true)
    Bootcamp toModel(BootcampRequest request);

    BootcampResponse toResponse(Bootcamp bootcamp);
}
