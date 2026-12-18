package com.example.resilient_api.infrastructure.adapters.persistenceadapter.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDate;
import java.time.LocalTime;

@Table("bootcamps")
@Getter
@Setter
@NoArgsConstructor
public class BootcampEntity {
    @Id
    private Long id;
    private String nombre;
    private String descripcion;

    @Column("fecha_lanzamiento")
    private LocalDate fechaLanzamiento;

    @Column("duracion_dias")
    private Integer duracionDias;

    @Column("hora_inicio")
    private LocalTime horaInicio;

    @Column("hora_fin")
    private LocalTime horaFin;
}
