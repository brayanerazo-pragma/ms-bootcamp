# Base de datos local de bootcamps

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
