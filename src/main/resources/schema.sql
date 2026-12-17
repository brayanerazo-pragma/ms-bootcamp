CREATE TABLE IF NOT EXISTS bootcamps (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL,
    descripcion VARCHAR(100) NOT NULL,
    fecha_lanzamiento DATE NOT NULL,
    duracion_dias INTEGER NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_bootcamps_nombre UNIQUE (nombre),
    CONSTRAINT chk_bootcamps_duracion CHECK (duracion_dias > 0)
);

CREATE TABLE IF NOT EXISTS bootcamp_capacidades (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bootcamp_id BIGINT NOT NULL,
    capacidad_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_bootcamp_capacidad UNIQUE (bootcamp_id, capacidad_id),
    CONSTRAINT chk_bootcamp_capacidad_id CHECK (capacidad_id > 0),
    CONSTRAINT fk_bootcamp_capacidad_bootcamp
        FOREIGN KEY (bootcamp_id) REFERENCES bootcamps(id) ON DELETE CASCADE
);
