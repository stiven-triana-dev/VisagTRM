# VisagTRM

[![Pruebas](https://github.com/stiven-triana-dev/VisagTRM/actions/workflows/pruebas.yml/badge.svg)](https://github.com/stiven-triana-dev/VisagTRM/actions/workflows/pruebas.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)

Un bot de Telegram que dice cuánto está el dólar en Colombia (la **TRM**) y avisa cuando cruza el valor que cada persona elige. Por ejemplo: «avísame cuando el dólar baje de $3.500».

Los datos salen de la API pública de [datos.gov.co](https://www.datos.gov.co/resource/32sa-8pi3.json), donde la Superintendencia Financiera publica la TRM de cada día. Es gratis y no pide llave.

> **Estado:** etapa 1 de 5. Ya está el núcleo: el cliente de la API de la TRM y las reglas de las alertas, con sus pruebas. El bot de Telegram, la base de datos, Redis, RabbitMQ y la publicación vienen en las siguientes etapas.

## Qué hará

| Comando | Qué hace |
| --- | --- |
| `/hoy` | La TRM vigente y cuánto cambió frente a la anterior. |
| `/historial 7` | Las últimas TRM y si subió o bajó. |
| `/alerta menor 3500` | Avisa cuando el dólar baje de $3.500. |
| `/alerta mayor 3600` | Avisa cuando suba de $3.600. |
| `/alertas` y `/borrar 2` | Ver y borrar las alertas. |

Cada día hábil el bot revisará si salió una TRM nueva y avisará a quien tenga una alerta que se cumpla.

## Etapas

| Etapa | Qué incluye | Estado |
| --- | --- | --- |
| 1 | Cliente de la API de la TRM con reintentos y tiempo de espera, reglas de las alertas y pruebas | ✅ |
| 2 | El bot: webhook de Telegram, comandos y PostgreSQL con Flyway | Pendiente |
| 3 | Redis (caché y límite de mensajes) y RabbitMQ (cola de avisos con reintentos) | Pendiente |
| 4 | Publicación en Render con Neon, Upstash y CloudAMQP, y la revisión diaria con GitHub Actions | Pendiente |
| 5 | Cierre del README y tarjeta en el portafolio | Pendiente |

## Cómo funciona el núcleo

```mermaid
flowchart LR
    B["Bot<br/>etapa 2"] --> C["ClienteTrm<br/>reintentos y tiempo de espera"]
    C -->|GET ?$order=vigenciadesde DESC&$limit=N| D[("datos.gov.co<br/>TRM de la Superintendencia")]
    B --> A["Alerta<br/>¿cruzó el valor?"]
    B --> V["Variación<br/>cuánto subió o bajó"]
```

**El cliente de la TRM** (`ClienteTrm`):

- Pide a la API las TRM ordenadas de la más nueva a la más vieja, entre 1 y 60.
- Espera máximo 5 segundos para conectarse y 10 para recibir la respuesta. Si la API se cuelga, el bot no se queda esperando para siempre.
- Si la API falla del lado del servidor (`5xx`), pide esperar (`429`) o no hay conexión, **reintenta hasta 3 veces**, esperando 1 segundo y luego 2. Si falla del lado del cliente (por ejemplo un `404`), no reintenta, porque repetir la misma petición daría el mismo error.
- Revisa cada dato antes de usarlo: que esté completo, que sea en pesos (`COP`), que el valor sea un número positivo y que la vigencia no esté al revés. Si algo no cuadra, lanza `TrmNoDisponibleException` con el motivo, en vez de mostrar un número equivocado.

**Las alertas** (`Alerta`):

- Una alerta es «menor» o «mayor» que un valor entre $1.000 y $20.000, con máximo dos decimales.
- Se cumple solo si el dólar **cruza** el valor. Igualarlo no cuenta.
- **No repite el aviso:** avisa cuando el dólar pasa al otro lado, no todos los días mientras siga ahí. Si se devuelve y vuelve a cruzar, avisa otra vez.

## Tecnologías y por qué

| Herramienta | Para qué | Por qué la elegí |
| --- | --- | --- |
| **Java 21 + Spring Boot 4.1** | Todo el proyecto | Es mi stack principal, el mismo de UniGest, y el que más piden las ofertas de backend. |
| **RestClient** de Spring | Llamar la API de la TRM | Viene con Spring, se le pueden poner tiempos de espera y convierte el JSON en objetos sin código extra. |
| **JUnit 5 + AssertJ** | Pruebas | Las pruebas parametrizadas revisan muchos casos de las reglas con una sola prueba. |
| **WireMock** | Simular la API de la TRM | Puedo hacer que la API falle, tarde o responda basura, cosa que con la API real no puedo controlar. |
| **JaCoCo** | Cobertura de código | El informe y el mínimo corren con `mvn test`. |
| **GitHub Actions** | Correr las pruebas en cada cambio | Gratis en repositorios públicos. |

## Pruebas

```bash
mvn clean test
```

**51 pruebas**, ninguna depende de internet:

- **Cliente de la TRM (18, con WireMock).** Trae la vigente y las últimas en orden, y comprueba qué parámetros manda. Reintenta tras un `500` y tras un `429`, espera el doble entre intentos y se rinde al tercero. No reintenta un `404`. Corta la espera si la API tarda demasiado y reintenta si no hay conexión. Rechaza una lista vacía, una respuesta que no es JSON, otra moneda, un valor que no es número o no es positivo, una vigencia al revés y una TRM incompleta. Si alguien interrumpe la espera entre intentos, se detiene y no vuelve a llamar.
- **Alertas (29).** Cuándo se cumple cada tipo y que igualar el valor no cuente. Que avise al cruzar, que no repita y que vuelva a avisar si el dólar se devuelve y cruza otra vez. Los límites del valor y las formas de escribir el tipo («menor», «baja», «<», «mayor», «sube», «>»).
- **Variación (3).** Cuánto subió o bajó en pesos y en porcentaje.
- **Estado (1).** `GET /api/estado` responde `ok`.

**Cobertura (medida con JaCoCo en GitHub Actions el 13 de diciembre de 2026): 96,2 % de las líneas, 94,1 % de las ramas y 87,5 % de los métodos.** Si baja de 93 %, 90 % u 85 %, `mvn test` falla.

Para saber si las pruebas sirven de verdad, rompí a propósito dos reglas. Sin reintentos fallaron 6 pruebas del cliente; con la regla del cruce rota, de modo que avisara todos los días, falló la prueba que cuida que el aviso no se repita. Después las dejé como estaban.

También probé el cliente una vez contra la API real: trajo la TRM del 12 de diciembre de 2026, $3.507,07, vigente hasta el 14.

## Correrlo en tu computador

Necesitas Java 21 y Maven.

```bash
mvn spring-boot:run
```

Queda en `http://localhost:8080/api/estado`.

## Lo que aprendí

1. **Una API externa falla, y hay que decidir qué hacer en cada caso.** No todo error merece otro intento: un `503` o una conexión caída pueden arreglarse solos, pero un `404` va a seguir siendo `404`. Reintentar sin pensar solo carga más a un servicio que ya está mal.
2. **Esperar cada vez más entre intentos.** Si la API está saturada, reintentar de inmediato empeora las cosas. Por eso la espera se duplica: 1 segundo, luego 2.
3. **Probar los fallos sin depender de la suerte.** Con la API real no puedo hacer que falle cuando quiero. WireMock me deja simular un `500`, un `429`, una respuesta lenta o un HTML en vez de JSON, y así cada camino de error tiene su prueba.
4. **Probar el tiempo sin esperar el tiempo.** Las esperas entre intentos pasan por una interfaz `Pausa`. En producción duerme de verdad; en las pruebas solo anota cuánto habría esperado, así compruebo el 1 y el 2 sin que las pruebas tarden.
5. **No confiar en los datos de afuera.** La API es del Gobierno, pero igual reviso la moneda, el valor y las fechas antes de mostrar algo. Prefiero decir «no pude traer la TRM» que mostrar un dólar equivocado.
6. **Un fin de semana tiene una sola TRM.** La que empezó a regir el sábado 12 de diciembre de 2026 vale hasta el lunes 14. Por eso guardo las dos fechas de vigencia y no asumo una TRM por día.

## Autor

Stiven Triana, estudiante de Ingeniería de Sistemas. Más proyectos en [mi portafolio](https://stiven-triana-dev.github.io/).
