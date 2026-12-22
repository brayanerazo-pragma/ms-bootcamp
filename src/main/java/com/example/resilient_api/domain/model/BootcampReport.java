package com.example.resilient_api.domain.model;

import java.util.List;

/** Foto del bootcamp al registrarse: se puede enviar aunque el bootcamp o sus capacidades cambien despues. */
public record BootcampReport(Bootcamp bootcamp, List<Capacity> capacidades) {
}
