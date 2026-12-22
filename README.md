# Base de datos local de bootcamps

El servidor HTTP escucha en `8083` por defecto y se puede cambiar con
`SERVER_PORT`. Para conectar con `ms-capacidad` local, configura
`CAPACITY_SERVICE_BASE_URL=http://localhost:8082`. Los puertos HTTP son
independientes de los puertos de las bases de datos.

Copia `.env.example` a `.env` si no existe y define `DB_PASSWORD` y
`MYSQL_ROOT_PASSWORD` locales. Ejecuta `docker compose up -d` desde este
repositorio y espera a que `docker compose ps` indique un MySQL saludable.

Este micro usa su propio contenedor y volumen MySQL, accesible desde el equipo en
`localhost:3309`. La base es `bootcamp_db` y el usuario `bootcamp_user`.
Dentro del contenedor MySQL escucha en 3306. Los otros micros usan tecnologia
3307, capacidad 3308 y persona 3310. No uses el mismo nombre de proyecto
Compose para los distintos micros.
Compose publica los puertos en todas las interfaces del equipo; restringe el
acceso mediante el firewall si no deseas conexiones desde otros equipos.

Compose carga `.env`, pero Spring Boot no. Exporta `DB_HOST`, `DB_PORT`,
`DB_NAME`, `DB_USERNAME` y `DB_PASSWORD` antes de iniciar la aplicacion.
Actualiza tambien el puerto en las configuraciones de ejecucion del IDE.

En IntelliJ crea una conexion MySQL con esos datos e ingresa `DB_PASSWORD`
desde tu `.env`. Para administrar todos los esquemas de esta instancia, usa
otra conexion como `root`, con `MYSQL_ROOT_PASSWORD`, sin limitar la base,
y selecciona los esquemas en Schemas. Root ya lo crea la imagen al inicializar
el volumen; no lo uses en la aplicacion. Cada servidor necesita su propia
conexion root, no existe un usuario global entre contenedores.

Las variables de inicializacion solo se aplican a volumenes nuevos. Cambiar
`.env` no cambia las claves ni migra datos existentes de una instancia
compartida. Respalda y migra esos datos explicitamente si los hay; no elimines
volumenes para corregir credenciales. Tras cambiar un puerto, ejecuta otra vez
`docker compose up -d`. No guardes contrasenas en archivos versionados.

## Listar bootcamps

`GET /bootcamps` requiere una unica cabecera `X-Role: ADMIN`. Esta cabecera
es un filtro declarativo y no autentica ni autoriza efectivamente al cliente.
Los parametros opcionales son `page` (desde 0, por defecto 0), `size` (1 a
100, por defecto 10), `sortBy` (`nombre` o `cantidadCapacidades`, por defecto
`nombre`) y `direction` (`ASC` o `DESC`, por defecto `ASC`, sin distinguir
mayusculas). Los empates se ordenan por ID ascendente. Los valores invalidos
o los parametros repetidos devuelven 400.

La respuesta contiene `content`, `totalElements`, `totalPages`, `page`, `size`,
`sortBy` y `direction`. Cada bootcamp incluye sus datos y `capacidades`; cada
capacidad incluye `id`, `nombre` y `tecnologias`, con `id` y `nombre`. Las
capacidades inexistentes se omiten; el orden por cantidad utiliza todas las
asociaciones almacenadas, incluidas las que ya no existen.

Configure `CAPACITY_SERVICE_BASE_URL` para apuntar a `ms-capacidad` (necesario para
consultar capacidades; sin configurarlo el listado devuelve 503 cuando la
pagina contiene asociaciones) y `CAPACITY_SERVICE_TIMEOUT` para el tiempo maximo por
intento (por defecto `2s`). Se consulta solamente la pagina actual, en lotes de
hasta 100 IDs deduplicados. Hay dos reintentos para fallos de red, timeout y
respuestas 5xx, con espera exponencial inicial de 200 ms. Si falla la consulta
o no se puede leer su respuesta, se devuelve 503 sin datos parciales.

La documentacion interactiva esta en `/swagger-ui.html` y OpenAPI en
`/v3/api-docs`.

## Validacion de capacidades al registrar

`POST /bootcamps` comprueba en ms-capacidad (`POST /capacidades/por-ids`) que todas las capacidades
indicadas existan antes de guardar el bootcamp. Si alguna no existe responde `404` con codigo
`404-BOOTCAMP-02` y `param: capacidadIds`; si ms-capacidad no responde, `503` (`503-BOOTCAMP-01`) y
no se guarda nada. Los IDs repetidos o no positivos y la cantidad (1 a 4) siguen validandose antes
con `400`. Decision del usuario (2026-12-18); la HU 4 original no lo exige.

## Horario y consulta por ID

`POST /bootcamps` acepta `horaInicio` y `horaFin` (`HH:mm`, zona `America/Bogota`,
sin conversion) como campos opcionales, que se envian juntos con `horaInicio < horaFin`.
Si se omiten ambos, el bootcamp ocupa el dia completo (`00:00` a `23:59`), de modo
que la regla de no solapamiento de ms-persona lo trata como un bootcamp de todo el dia.
Si se envia solo uno, tienen otro formato o no cumplen el orden responde 400. `fechaFin` no se envia: se calcula como
`fechaLanzamiento + duracionDias - 1` (ambos dias incluidos) y no se guarda.

`GET /bootcamps/{id}` devuelve `id`, `nombre`, `fechaLanzamiento`,
`duracionDias`, `fechaFin`, `horaInicio` y `horaFin`. No exige `X-Role` (consulta
entre servicios, la usara ms-persona). 404 si no existe, 400 si el ID no es un
entero positivo. El registro y el listado tambien incluyen `fechaFin` y las horas.

`schema.sql` agrega `hora_inicio` y `hora_fin` (`TIME NOT NULL`) solo al crear la
tabla. Una base local creada antes de esta HU necesita recrear la tabla
`bootcamps`; no se hace ninguna migracion ni se borran datos automaticamente.

## Aviso a ms-reporte al registrar (HU-008)

Tras guardar un bootcamp, `ms-bootcamp` envia `POST /reportes/bootcamps` a
ms-reporte con `bootcampId`, `nombre`, `descripcion`, `fechaLanzamiento`,
`duracion` (en dias) y las capacidades con sus tecnologias, obtenidas de
ms-capacidad. El aviso se guarda en la tabla `reportes_pendientes` dentro de la
misma transaccion que el bootcamp (outbox) y una tarea en segundo plano lo envia
cada 2s: la respuesta del registro no espera a ms-reporte. Cada envio usa timeout
(`REPORT_SERVICE_TIMEOUT`, def. 2s) y hasta 2 reintentos ante timeout, errores de
red o 5xx. Si aun asi falla, el aviso queda pendiente y se reintenta con esperas
crecientes de hasta 15s, incluso tras reiniciar ms-bootcamp. La entrega es "al
menos una vez"; ms-reporte es idempotente por `bootcampId`. Los bootcamps creados
antes de existir la tabla no se reenvian. Variables:
`REPORT_SERVICE_BASE_URL` (def. http://localhost:8085) y `REPORT_SERVICE_TIMEOUT`.
La propiedad `report-service.delivery.enabled=false` desactiva el envio.

No se notifica la eliminacion: la HU-006 deja pendiente decidir si se conserva
el historial del reporte, y no se borran reportes hasta resolverlo.

## Eliminar bootcamps

`DELETE /bootcamps/{id}` requiere una unica cabecera `X-Role: ADMIN` (403 si
falta) y un `id` entero positivo (400 si no lo es). Borra el bootcamp y sus
asociaciones en una transaccion local y luego pide a `ms-capacidad`
(`POST /capacidades/eliminaciones`, HU-6A) borrar solo las capacidades que no
usa ningun otro bootcamp. La respuesta es
`{"bootcampId":1,"pending":false,"capacidades":[{"id":2,"status":"ELIMINADA"}]}`.

| Codigo | Significado |
|---|---|
| 200 | Eliminacion terminada, o el bootcamp no tenia capacidades exclusivas. |
| 202 | El bootcamp ya se borro, pero `ms-capacidad` no termino (no disponible, timeout o 202). |
| 404 | No existe el bootcamp ni una eliminacion pendiente con ese ID. |
| 409 | `ms-capacidad` rechazo la operacion; queda en revision y no se reintenta. |

Ante 202, repite el mismo `DELETE`: se reutilizan la misma `Idempotency-Key` y
los mismos IDs guardados en `bootcamp_eliminaciones` y
`bootcamp_eliminacion_capacidades`. No hay reintentos en segundo plano. Una
eliminacion en revision responde 409 hasta que se resuelva manualmente. Si la
respuesta de capacidad no confirma la clave, todos los IDs y estados esperados,
la operacion permanece pendiente para evitar una confirmacion incompleta.

`schema.sql` crea el indice `idx_bootcamp_capacidades_capacidad` solo al crear
la tabla `bootcamp_capacidades`. En bases existentes agregalo manualmente:
`ALTER TABLE bootcamp_capacidades ADD INDEX idx_bootcamp_capacidades_capacidad (capacidad_id, bootcamp_id);`

Limitaciones: no hay atomicidad distribuida entre micros; dos eliminaciones
concurrentes que comparten capacidades pueden provocar un deadlock en MySQL
(500); y un bootcamp registrado durante la eliminacion puede asociarse a una
capacidad que se esta borrando.
