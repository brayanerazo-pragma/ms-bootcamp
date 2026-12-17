package com.example.resilient_api.infrastructure.adapters.persistenceadapter.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bootcamp_capacidades")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BootcampCapacityEntity {
    @Id
    private Long id;

    @Column("bootcamp_id")
    private Long bootcampId;

    @Column("capacidad_id")
    private Long capacidadId;
}
