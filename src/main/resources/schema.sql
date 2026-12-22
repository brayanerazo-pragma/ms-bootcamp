CREATE TABLE IF NOT EXISTS bootcamps (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL,
    descripcion VARCHAR(100) NOT NULL,
    fecha_lanzamiento DATE NOT NULL,
    duracion_dias INTEGER NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_bootcamps_nombre UNIQUE (nombre),
    CONSTRAINT chk_bootcamps_duracion CHECK (duracion_dias > 0),
    CONSTRAINT chk_bootcamps_horario CHECK (hora_inicio < hora_fin)
);

CREATE TABLE IF NOT EXISTS bootcamp_capacidades (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bootcamp_id BIGINT NOT NULL,
    capacidad_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_bootcamp_capacidad UNIQUE (bootcamp_id, capacidad_id),
    CONSTRAINT chk_bootcamp_capacidad_id CHECK (capacidad_id > 0),
    CONSTRAINT fk_bootcamp_capacidad_bootcamp
        FOREIGN KEY (bootcamp_id) REFERENCES bootcamps(id) ON DELETE CASCADE,
    INDEX idx_bootcamp_capacidades_capacidad (capacidad_id, bootcamp_id)
);

-- Eliminaciones de bootcamps cuyas capacidades exclusivas siguen pendientes en ms-capacidad.
CREATE TABLE IF NOT EXISTS bootcamp_eliminaciones (
    bootcamp_id BIGINT NOT NULL,
    operation_key CHAR(36) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    PRIMARY KEY (bootcamp_id),
    CONSTRAINT uq_bootcamp_eliminacion_key UNIQUE (operation_key),
    CONSTRAINT chk_bootcamp_eliminacion_estado CHECK (estado IN ('PENDIENTE', 'REVISION'))
);

-- Reportes pendientes de entregar a ms-reporte. Sin FK: el reporte se conserva aunque se borre el bootcamp.
CREATE TABLE IF NOT EXISTS reportes_pendientes (
    bootcamp_id BIGINT NOT NULL,
    payload TEXT NOT NULL,
    intentos INTEGER NOT NULL DEFAULT 0,
    proximo_intento TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (bootcamp_id),
    INDEX idx_reportes_pendientes_intento (proximo_intento)
);

CREATE TABLE IF NOT EXISTS bootcamp_eliminacion_capacidades (
    bootcamp_id BIGINT NOT NULL,
    capacidad_id BIGINT NOT NULL,
    PRIMARY KEY (bootcamp_id, capacidad_id),
    CONSTRAINT fk_bootcamp_eliminacion_capacidad
        FOREIGN KEY (bootcamp_id) REFERENCES bootcamp_eliminaciones(bootcamp_id) ON DELETE CASCADE
);
