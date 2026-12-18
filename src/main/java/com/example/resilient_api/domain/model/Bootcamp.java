package com.example.resilient_api.domain.model;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record Bootcamp(
        Long id,
        String nombre,
        String descripcion,
        LocalDate fechaLanzamiento,
        Integer duracionDias,
        LocalTime horaInicio,
        LocalTime horaFin,
        List<Long> capacidadIds) {

    /** Horario diario que se asigna cuando la solicitud no indica horas: el dia completo. */
    public static final LocalTime HORA_INICIO_POR_DEFECTO = LocalTime.of(0, 0);
    public static final LocalTime HORA_FIN_POR_DEFECTO = LocalTime.of(23, 59);

    public Bootcamp {
        capacidadIds = capacidadIds == null
                ? null
                : Collections.unmodifiableList(new ArrayList<>(capacidadIds));
    }

    /** Ultimo dia del bootcamp, incluido: fechaLanzamiento + duracionDias - 1. */
    public LocalDate fechaFin() {
        return fechaLanzamiento.plusDays(duracionDias - 1L);
    }

    public static Bootcamp validateForRegistration(Bootcamp bootcamp, LocalDate today) {
        if (bootcamp == null) {
            throw new BusinessException(TechnicalMessage.INVALID_REQUEST);
        }

        String normalizedName = bootcamp.nombre == null ? null : bootcamp.nombre.strip();
        String normalizedDescription = bootcamp.descripcion == null ? null : bootcamp.descripcion.strip();

        if (normalizedName == null || normalizedName.isBlank() || codePointLength(normalizedName) > 50) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_NAME);
        }
        if (normalizedDescription == null || normalizedDescription.isBlank()
                || codePointLength(normalizedDescription) > 100) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_DESCRIPTION);
        }
        if (bootcamp.fechaLanzamiento == null || !bootcamp.fechaLanzamiento.isAfter(today)) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_LAUNCH_DATE);
        }
        if (bootcamp.duracionDias == null || bootcamp.duracionDias <= 0) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_DURATION);
        }
        boolean sinHoras = bootcamp.horaInicio == null && bootcamp.horaFin == null;
        LocalTime horaInicio = sinHoras ? HORA_INICIO_POR_DEFECTO : bootcamp.horaInicio;
        LocalTime horaFin = sinHoras ? HORA_FIN_POR_DEFECTO : bootcamp.horaFin;
        if (horaInicio == null || horaFin == null || !horaInicio.isBefore(horaFin)) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE);
        }
        List<Long> capacidadIds = bootcamp.capacidadIds;
        if (capacidadIds == null || capacidadIds.isEmpty() || capacidadIds.size() > 4) {
            throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_COUNT);
        }

        Set<Long> uniqueIds = new HashSet<>();
        for (Long capacidadId : capacidadIds) {
            if (capacidadId == null || capacidadId <= 0 || !uniqueIds.add(capacidadId)) {
                throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_IDS);
            }
        }

        return new Bootcamp(bootcamp.id, normalizedName, normalizedDescription,
                bootcamp.fechaLanzamiento, bootcamp.duracionDias, horaInicio, horaFin,
                capacidadIds);
    }

    private static int codePointLength(String value) {
        return value.codePointCount(0, value.length());
    }
}
