# Quarkus Strangler POC

Base técnica para evaluar enrutamiento condicional por el header `caller-name` durante una migración con patrón Strangler.

## Decisiones de la base

- Quarkus 3.33.5.
- Java 21.
- Endpoint inicial `GET /data`.
- Programación síncrona e imperativa.
- Sin `Uni`, `Multi`, Streams de Java, Virtual Threads ni APIs HTTP asíncronas.
- Un único `java.net.http.HttpClient` reutilizable.
- Un host, path y timeout independiente por caller.
- Configuración cargada al arrancar; cualquier cambio requiere reinicio.
- Fallback opcional hacia el sistema legado.
- Allowlist de headers propagados.

Quarkus REST ejecuta explícitamente el endpoint mediante `@Blocking`. La llamada HTTP saliente utiliza `HttpClient.send`, por lo que el event loop no se bloquea, aunque cada petición ocupa un worker thread mientras espera al destino.

## Flujo

1. El consumidor llama `GET /data`.
2. `RouteRegistry` valida y normaliza `caller-name`.
3. Se selecciona una ruta específica o el fallback legado.
4. `DestinationClient` crea la URI usando el host, path y query originales.
5. Se propagan únicamente `Authorization` y `X-Correlation-Id`.
6. El gateway devuelve el status, cuerpo y `Content-Type` del destino.

## Configuración

```properties
strangler.connect-timeout=2S

strangler.routes.caller-a.base-uri=http://service-a:8080
strangler.routes.caller-a.path=/data-a
strangler.routes.caller-a.timeout=2S

strangler.routes.caller-b.base-uri=http://service-b:8080
strangler.routes.caller-b.path=/data-b
strangler.routes.caller-b.timeout=3S

strangler.default-route.base-uri=http://legacy:8080
strangler.default-route.path=/data
strangler.default-route.timeout=5S
```

Los valores también pueden proporcionarse mediante variables de entorno para las rutas incluidas en `application.properties`.

## Agregar una ruta

Añadir tres propiedades y reiniciar:

```properties
strangler.routes.caller-d.base-uri=http://service-d:8080
strangler.routes.caller-d.path=/data-d
strangler.routes.caller-d.timeout=2S
```

Después del reinicio:

```bash
curl \
  -H 'caller-name: caller-d' \
  -H 'X-Correlation-Id: demo-123' \
  'http://localhost:8080/data?id=10&tipo=A'
```

Los callers se comparan sin distinguir mayúsculas y minúsculas y eliminando espacios en los extremos.

## Ejecutar

El proyecto incluye Maven Wrapper porque Quarkus 3.33 requiere Maven 3.9 o superior:

```bash
./mvnw quarkus:dev
```

La aplicación espera que los destinos configurados estén disponibles.

## Pruebas

```bash
./mvnw test
```

Las pruebas levantan destinos HTTP simulados con hosts/puertos diferentes y verifican:

- Normalización y selección de ruta.
- Propagación de query params.
- Propagación de headers permitidos.
- Fallback al legado.
- Header obligatorio.
- Propagación de errores funcionales.
- Timeout como HTTP 504.
- Conexión rechazada como HTTP 502.

## Errores propios del gateway

- `400 MISSING_CALLER_NAME`.
- `404 ROUTE_NOT_FOUND` cuando no existe fallback.
- `502 DESTINATION_UNAVAILABLE`.
- `502 DESTINATION_INTERRUPTED`.
- `504 DESTINATION_TIMEOUT`.

Los errores 4xx y 5xx producidos por el destino no se transforman.

## Validación al arrancar

La aplicación no inicia cuando una ruta contiene:

- URI no absoluta o diferente de HTTP/HTTPS.
- URI con query o fragment.
- Path vacío, sin `/` inicial, con query o fragment.
- Timeout igual o menor que cero.
- Caller duplicado después de normalizar.

## Próximas estrategias a evaluar

Esta base permite profundizar sin convertir todavía la POC en gateway productivo:

1. Métricas por caller, ruta, status y duración.
2. Prueba reproducible de concurrencia y saturación del worker pool.
3. Configuración de tamaño máximo de respuesta.
4. Políticas de seguridad y ocultamiento de información sensible en logs.
5. Circuit breaker y retries únicamente si el caso lo requiere.
6. Propagación de tracing con OpenTelemetry.
7. Comparación de rendimiento frente a un gateway especializado.
