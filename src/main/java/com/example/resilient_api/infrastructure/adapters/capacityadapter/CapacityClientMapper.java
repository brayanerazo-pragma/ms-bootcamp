package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import com.example.resilient_api.application.config.MapStructConfig;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.model.CapacityDeletion;
import org.mapstruct.Mapper;

@Mapper(config = MapStructConfig.class)
public interface CapacityClientMapper {
    Capacity toModel(CapacityClientDto response);
    Capacity.Technology toModel(CapacityClientDto.TechnologyDto response);
    CapacityDeletion toModel(CapacityDeletionClientDto.ResultDto response);
}
