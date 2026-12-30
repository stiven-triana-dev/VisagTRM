# VisagTRM

[![Pruebas](https://github.com/stiven-triana-dev/VisagTRM/actions/workflows/pruebas.yml/badge.svg)](https://github.com/stiven-triana-dev/VisagTRM/actions/workflows/pruebas.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)

Un bot de Telegram que dice cuánto está el dólar en Colombia (la **TRM**) y avisa cuando cruza el valor que cada persona elige. Por ejemplo: «avísame cuando el dólar baje de $3.500».

Los datos salen de la API pública de [datos.gov.co](https://www.datos.gov.co/resource/32sa-8pi3.json), donde la Superintendencia Financiera publica la TRM de cada día. Es gratis y no pide llave.

> **Terminado y en línea:** escríbele a [@VisagTrmBot](https://t.me/VisagTrmBot) en Telegram. Dos veces al día revisa la TRM y avisa a quien tenga una alerta que se cumpla. Está también en [mi portafolio](https://stiven-triana-dev.github.io/).

## Pruébalo

1. Abre [t.me/VisagTrmBot](https://t.me/VisagTrmBot) y pulsa **Iniciar**.
2. Escribe `/hoy` para ver la TRM vigente.
3. Escribe `/alerta menor 3500` (o el valor que quieras) y el bot te avisará cuando el dólar cruce ese valor.

Funciona en el plan gratis de Render: si nadie le ha escrito en un rato, el bot está dormido y **la primera respuesta puede tardar cerca de un minuto**. Telegram espera y reintenta solo; después responde enseguida.

## Comandos

| Comando | Qué hace |
| --- | --- |
| `/start` o `/ayuda` | Saludo y lista de comandos. |
| `/hoy` | La TRM vigente y cuánto cambió frente a la anterior. |
| `/historial 7` | Las últimas TRM (de 1 a 30) y si subió o bajó. |
| `/alerta menor 3500` | Avisa cuando el dólar baje de $3.500. |
| `/alerta mayor 3600` | Avisa cuando suba de $3.600. |
| `/alertas` y `/borrar 2` | Ver y borrar las alertas. Cada persona tiene máximo 5. |

Acepta los valores como se escriben en Colombia (`3500`, `3.500` o `3500,50`) y responde igual: «Dólar hoy (TRM): $3.507,07».

Dos veces al día, a las 7:17 a. m. y 1:17 p. m., cron-job.org le pide a GitHub Actions que corra la revisión, y GitHub llama a `POST /tareas/revisar`, que busca la TRM nueva y avisa a quien tenga una alerta que se cumpla.

## Etapas

| Etapa | Qué incluye | Estado |
| --- | --- | --- |
| 1 | Cliente de la API de la TRM con reintentos y tiempo de espera, reglas de las alertas y pruebas | ✅ |
| 2 | El bot: webhook de Telegram, comandos y PostgreSQL con Flyway | ✅ |
| 3 | Redis (caché y límite de mensajes), RabbitMQ (cola de mensajes con reintentos y cola de fallidos) y la revisión de alertas con el patrón *outbox* | ✅ |
| 4 | Publicación en Render con Neon, Upstash y CloudAMQP, y la revisión diaria con GitHub Actions | ✅ |
| 5 | Cierre del README y tarjeta en el portafolio | ✅ |

## Cómo funciona

```mermaid
flowchart LR
    T["Telegram"] -->|POST /telegram/webhook<br/>con encabezado secreto| W["WebhookController"]
    W --> S["ServicioBot"]
    S -->|límite por persona| R[("Redis<br/>caché de la TRM<br/>y contadores")]
    S -->|una transacción:<br/>mensaje + cambios| DB[("PostgreSQL<br/>usuarios, alertas, trm,<br/>avisos, mensajes")]
    S --> C["TrmEnCache → ClienteTrm"]
    C --> D[("datos.gov.co")]
    CJ["cron-job.org<br/>7:17 y 13:17"] -->|lanza el flujo| GH["GitHub Actions<br/>espera a que despierte"]
    GH -->|POST /tareas/revisar| RV["RevisorAlertas"]
    RV -->|avisos PENDIENTE| DB
    W -->|respuesta| Q[["RabbitMQ<br/>visagtrm.mensajes"]]
    RV -->|aviso| Q
    Q --> CM["ConsumidorMensajes<br/>3 intentos"]
    CM -->|sendMessage| T
    CM -->|si falla 3 veces| F[["visagtrm.mensajes.fallidos"]]
```

**El webhook** (`WebhookController`):

- Telegram manda cada mensaje a `POST /telegram/webhook` con el encabezado `X-Telegram-Bot-Api-Secret-Token`. Si falta o no coincide, responde `401` y no hace nada. La comparación es en tiempo constante (`MessageDigest.isEqual`), para no dar pistas a quien intente adivinar el secreto. Si el secreto no está configurado, rechaza todo.
- La respuesta no se envía ahí mismo: va a la cola de RabbitMQ y el webhook responde `200` de inmediato. Si RabbitMQ no está disponible, responde directo a Telegram para no dejar a nadie sin respuesta.

**Un mensaje, una respuesta** (`ServicioBot`):

- Telegram reintenta si el bot tarda, por ejemplo mientras Render lo despierta. Por eso cada mensaje se anota por su `update_id` en `mensajes_procesados`. Si llega repetido, se ignora.
- Anotar el mensaje y guardar sus cambios (crear o borrar una alerta) va en **una sola transacción**: o queda todo o no queda nada. La respuesta se envía después.
- Consultar la TRM va **fuera** de esa transacción, para no tener una conexión de la base abierta mientras se espera a datos.gov.co.
- Solo atiende chats privados. En un grupo, a un comando responde que solo funciona en privado y no guarda nada; el resto lo ignora.

**La cola de mensajes** (`Mensajeria` y `ConsumidorMensajes`):

- Todo lo que el bot envía, respuestas y avisos, pasa por la cola `visagtrm.mensajes`. El consumidor lo manda a Telegram; si falla, lo reintenta 2 veces más, esperando 1 y luego 2 segundos. Si sigue fallando, el mensaje pasa a `visagtrm.mensajes.fallidos` en vez de perderse.
- Que Render duerma el servidor deja de ser un problema: los mensajes esperan en la cola y salen cuando despierta.
- El convertidor JSON solo acepta mensajes de mi propio paquete (`com.visagtrm.mensajeria`), así nadie puede colar otra clase por la cola.

**La revisión de alertas y el patrón *outbox*** (`RevisorAlertas`):

- `POST /tareas/revisar`, con su propia clave en el encabezado `X-Clave-Tareas`, trae la TRM vigente y revisa cada alerta. Si el dólar cruzó el valor, crea el aviso en la tabla `avisos` como `PENDIENTE`, en la **misma transacción** que guarda el último valor que vio la alerta.
- Solo después de guardar pone el aviso en la cola. El consumidor lo envía y lo marca `ENVIADO`.
- Si el servidor se cae entre guardar y encolar, el aviso no se pierde: sigue `PENDIENTE`, y la siguiente revisión vuelve a encolar los que lleven más de 10 minutos así.
- Nunca se avisa dos veces la misma TRM: la tabla `avisos` no admite dos filas con la misma alerta y la misma TRM, y el consumidor no reenvía un aviso que ya está `ENVIADO`.

**Redis** (`TrmEnCache` y `LimiteMensajes`):

- Guarda las últimas 40 TRM durante 30 minutos, así `/hoy` y `/historial` no llaman a datos.gov.co cada vez.
- La revisión diaria trae la TRM directo de la API, para no decidir con un dato viejo, y deja las 40 en Redis. Así el bot responde sin volver a pedirlas y Redis se usa todos los días aunque nadie escriba.
- Cuenta los mensajes de cada persona por minuto. Hasta 20 pasan; el 21 recibe «Vas muy rápido» y los siguientes se ignoran hasta el otro minuto.
- **Si Redis se cae, el bot sigue funcionando:** sin caché consulta directo a la API, y sin contador deja pasar los mensajes. Redis acelera y protege, pero no puede tumbar el bot.

**La TRM de hoy, no la de mañana:** `/hoy` y la revisión usan la TRM cuya vigencia ya empezó en Colombia (`America/Bogota`), aunque datos.gov.co ya tenga publicada la del día siguiente.

**Las alertas en la base:**

- Cada persona numera sus alertas (1, 2, 3…) y los números no cambian al borrar otra. Así `/borrar 2` nunca borra una alerta equivocada si la lista cambió.
- El límite de 5 se revisa con la fila del usuario bloqueada (`SELECT … FOR UPDATE`). Si llegan varios `/alerta` al mismo tiempo, se atienden uno por uno y no pasan de 5.
- `/borrar` filtra por el chat de quien escribe: nadie puede borrar la alerta de otra persona.

**El cliente de la TRM** (`ClienteTrm`):

- Pide a la API las TRM ordenadas de la más nueva a la más vieja, entre 1 y 60.
- Espera máximo 5 segundos para conectarse y 10 para recibir la respuesta. Si la API se cuelga, el bot no se queda esperando para siempre.
- Si la API falla del lado del servidor (`5xx`), pide esperar (`429`) o no hay conexión, **reintenta hasta 3 veces**, esperando 1 segundo y luego 2. Si falla del lado del cliente (por ejemplo un `404`), no reintenta, porque repetir la misma petición daría el mismo error.
- Revisa cada dato antes de usarlo: que esté completo, que sea en pesos (`COP`), que el valor sea un número positivo y que la vigencia no esté al revés. Si algo no cuadra, lanza `TrmNoDisponibleException` con el motivo, en vez de mostrar un número equivocado.

**Las alertas** (`Alerta`):

- Una alerta es «menor» o «mayor» que un valor entre $1.000 y $20.000, con máximo dos decimales.
- Se cumple solo si el dólar **cruza** el valor. Igualarlo no cuenta.
- **No repite el aviso:** avisa cuando el dólar pasa al otro lado, no todos los días mientras siga ahí. Si se devuelve y vuelve a cruzar, avisa otra vez.

## Dónde corre

| Pieza | Servicio gratis | Región |
| --- | --- | --- |
| El bot (contenedor Docker) | Render | Ohio |
| PostgreSQL | Neon | Ohio (us-east-2) |
| Redis | Upstash | Ohio (us-east-2) |
| Cola de mensajes | CloudAMQP, plan «Loyal Lemming» con **LavinMQ** | Ohio (us-east-2) |
| Revisión de alertas (7:17 a. m. y 1:17 p. m. de Colombia) | cron-job.org lanza el flujo de GitHub Actions, que llama al bot; el horario propio de GitHub queda de respaldo | — |

- **Las claves viven solo en Render y en los secretos de GitHub**, nunca en el código. Pegué la dirección de Neon tal cual: el bot la convierte sola a JDBC con conexión segura verificada (`verify-full`).
- **El bot se registra solo en Telegram al arrancar:** le dice a Telegram su dirección, el secreto del webhook y el menú de comandos.
- **El Dockerfile limita la memoria a los 512 MB de Render y usa caché de arranque (CDS).** El CI construye la imagen, la arranca con PostgreSQL, Redis y RabbitMQ y falla si la caché no se usa. En el CI arranca en 1,8 segundos.
- **La revisión diaria espera a que Render despierte:** reintenta hasta 6 veces, cada 20 segundos, y protege su horario para que GitHub no lo apague tras 60 días sin cambios.
- **Comprobado en vivo el 14 de diciembre de 2026:** `/start`, `/hoy`, crear y borrar alertas desde el celular, y un aviso automático que llegó solo al lanzar la revisión. Ese aviso recorrió todo el circuito: GitHub Actions → Render → datos.gov.co → Neon → LavinMQ → Telegram.

## Tecnologías y por qué

| Herramienta | Para qué | Por qué la elegí |
| --- | --- | --- |
| **Java 21 + Spring Boot 4.1** | Todo el proyecto | Es mi stack principal, el mismo de UniGest, y el que más piden las ofertas de backend. |
| **RestClient** de Spring | Llamar la API de la TRM y la de Telegram | Viene con Spring, se le pueden poner tiempos de espera y convierte el JSON en objetos sin código extra. |
| **PostgreSQL + Flyway** | Guardar usuarios, alertas, TRM y mensajes | La base cambia con migraciones numeradas, igual que en mis otros proyectos. |
| **JdbcClient** de Spring | Hablar con la base | En UniGest usé JPA; aquí quise el SQL a la vista, porque lo importante (el bloqueo, el `ON CONFLICT`, el `RETURNING`) se ve en la consulta. |
| **RabbitMQ** (Spring AMQP) | Cola de mensajes con reintentos y cola de fallidos | Separa recibir de enviar: si Telegram falla o el servidor duerme, el mensaje espera en vez de perderse. |
| **Redis** (Spring Data Redis) | Caché de la TRM y límite de mensajes | Es rápido, las claves vencen solas y sirve igual si hay uno o varios servidores. |
| **Testcontainers** | PostgreSQL, Redis y RabbitMQ reales en las pruebas | Levanta los tres en Docker solo para las pruebas: lo que funciona ahí funciona en producción. |
| **Awaitility** | Esperar lo asíncrono en las pruebas | Las respuestas ahora llegan por la cola; Awaitility espera a que lleguen sin poner pausas fijas. |
| **JUnit 5 + AssertJ** | Pruebas | Las pruebas parametrizadas revisan muchos casos de las reglas con una sola prueba. |
| **WireMock** | Simular la API de la TRM y la de Telegram | Puedo hacer que la API falle, tarde o responda basura, cosa que con la API real no puedo controlar. |
| **JaCoCo** | Cobertura de código | El informe y el mínimo corren con `mvn test`. |
| **Docker + Render** | Publicarlo | Plan gratis; el mismo contenedor que se prueba en el CI es el que corre en Render. |
| **GitHub Actions** | Correr las pruebas en cada cambio y la revisión diaria | Gratis en repositorios públicos. |

## Pruebas

```bash
mvn clean test
```

**176 pruebas**, ninguna depende de internet:

- **El bot de punta a punta (21, con PostgreSQL, Redis y RabbitMQ reales en Testcontainers y WireMock haciendo de Telegram y de datos.gov.co).** Sin el secreto o con otro, `401` y nada guardado. Saluda por el nombre y guarda al usuario. Un mensaje repetido recibe una sola respuesta. Guarda la alerta con su número. No pasa de 5 alertas y el sexto mensaje igual queda anotado. Diez chats mandan 12 alertas al mismo tiempo cada uno y todos quedan con exactamente 1, 2, 3, 4 y 5. Nadie borra la alerta de otra persona. Los números no cambian al borrar. `/hoy` trae la TRM y la guarda, y no muestra la de mañana aunque ya esté publicada. La TRM queda en caché y no se vuelve a pedir, y la que trae la revisión le sirve al bot. Si la TRM no responde, el bot lo dice. En un grupo solo explica que funciona en privado. Si Telegram falla dos veces, a la tercera llega; si falla siempre, la respuesta termina en la cola de fallidos y la alerta no se duplica. El mensaje 21 del minuto recibe un aviso y el 22 nada. La revisión avisa una sola vez aunque se corra dos veces, pide su clave, y reenvía un aviso que quedó pendiente. Ignora los mensajes sin texto, como los stickers.
- **Caché, límite, cola y revisión sin Docker (20, con Mockito).** La caché guarda lo que trajo, no llama a la API si ya tiene, se actualiza cuando la revisión lo pide, y si Redis se cae sigue con la API. El límite arranca el minuto con el primer mensaje, avisa en el 21, ignora del 22 en adelante y deja pasar si Redis se cae. Si RabbitMQ se cae, la respuesta sale directo, y si también falla Telegram, el webhook no se rompe. Se quita la TRM que todavía no rige. El texto del aviso.
- **Comandos y números (48).** Los comandos, con y sin el nombre del bot (`/hoy@VisagTrmBot`), y cada error con su explicación. Los números como se escriben en Colombia, y los que no son claros, como `3,500`, se rechazan.
- **Textos (10).** Cómo se ve `/hoy` cuando subió, bajó, no cambió o vale todo el fin de semana; el historial con ↑ y ↓; la lista de alertas; los pesos, el porcentaje y las fechas en español.
- **Cliente de Telegram y registro del webhook (15, con WireMock).** Envía al chat correcto, recorta lo que pase de 4.096 caracteres, avisa si Telegram rechaza el mensaje sin mostrar el token, no se queda esperando si tarda y no intenta enviar sin token.
- **Cliente de la TRM (18, con WireMock).** Trae la vigente y las últimas en orden, y comprueba qué parámetros manda. Reintenta tras un `500` y tras un `429`, espera el doble entre intentos y se rinde al tercero. No reintenta un `404`. Corta la espera si la API tarda demasiado y reintenta si no hay conexión. Rechaza una lista vacía, una respuesta que no es JSON, otra moneda, un valor que no es número o no es positivo, una vigencia al revés y una TRM incompleta. Si alguien interrumpe la espera entre intentos, se detiene y no vuelve a llamar.
- **Dirección de la base (11).** Que la dirección de Neon se pueda pegar tal cual.
- **Alertas (29).** Cuándo se cumple cada tipo y que igualar el valor no cuente. Que avise al cruzar, que no repita y que vuelva a avisar si el dólar se devuelve y cruza otra vez. Los límites del valor y las formas de escribir el tipo («menor», «baja», «<», «mayor», «sube», «>»).
- **Variación (3) y estado (1).** Cuánto subió o bajó, y que `GET /api/estado` responda `ok`.

Las 21 del bot necesitan Docker. GitHub Actions lo tiene, así que corren en cada cambio; en un computador sin Docker se saltan y el resto corre normal.

**Cobertura (medida con JaCoCo en GitHub Actions el 14 de diciembre de 2026): 98,4 % de las líneas, 90,6 % de las ramas y 99,3 % de los métodos.** Si baja de 93 % en líneas, 90 % en ramas u 85 % en métodos, `mvn test` falla.

**Para saber si las pruebas sirven de verdad, rompo reglas a propósito.** En la etapa 1, sin reintentos fallaron 6 pruebas del cliente, y con la regla del cruce rota falló la que cuida que el aviso no se repita. En la etapa 2 rompí la anotación de mensajes, la revisión del secreto y el bloqueo del límite. Las dos primeras las detectaron 3 pruebas; el bloqueo no, y eso me enseñó algo (ver «Problemas»). En la etapa 3 rompí cinco reglas a la vez: el reenvío de avisos pendientes, el filtro de la TRM de mañana, el límite de mensajes, la caché y los reintentos de la cola. Fallaron 11 pruebas, y cada regla tuvo al menos una prueba de punta a punta que la detectó.

También probé el cliente una vez contra la API real: trajo la TRM del 12 de diciembre de 2026, $3.507,07, vigente hasta el 14.

## Correrlo en tu computador

Necesitas Java 21, Maven, PostgreSQL con una base `visagtrm`, Redis y RabbitMQ. Las direcciones se cambian con `DB_URL`, `DB_USER`, `DB_PASSWORD`, `REDIS_URL` y `RABBITMQ_URL`. Las tablas las crea Flyway al arrancar.

```bash
mvn spring-boot:run
```

Queda en `http://localhost:8080/api/estado`. Para que el webhook acepte mensajes hay que definir `TELEGRAM_SECRETO`, y para responder, `TELEGRAM_TOKEN`; sin ellos, el webhook rechaza todo. La revisión necesita `CLAVE_TAREAS`.

## Lo que aprendí

1. **Una API externa falla, y hay que decidir qué hacer en cada caso.** No todo error merece otro intento: un `503` o una conexión caída pueden arreglarse solos, pero un `404` va a seguir siendo `404`. Reintentar sin pensar solo carga más a un servicio que ya está mal.
2. **Esperar cada vez más entre intentos.** Si la API está saturada, reintentar de inmediato empeora las cosas. Por eso la espera se duplica: 1 segundo, luego 2.
3. **Probar los fallos sin depender de la suerte.** Con la API real no puedo hacer que falle cuando quiero. WireMock me deja simular un `500`, un `429`, una respuesta lenta o un HTML en vez de JSON, y así cada camino de error tiene su prueba.
4. **Probar el tiempo sin esperar el tiempo.** Las esperas entre intentos pasan por una interfaz `Pausa`. En producción duerme de verdad; en las pruebas solo anota cuánto habría esperado, así compruebo el 1 y el 2 sin que las pruebas tarden.
5. **No confiar en los datos de afuera.** La API es del Gobierno, pero igual reviso la moneda, el valor y las fechas antes de mostrar algo. Prefiero decir «no pude traer la TRM» que mostrar un dólar equivocado.
6. **Un fin de semana tiene una sola TRM.** La que empezó a regir el sábado 12 de diciembre de 2026 vale hasta el lunes 14. Por eso guardo las dos fechas de vigencia y no asumo una TRM por día.
7. **Un webhook recibe el mismo mensaje más de una vez.** Telegram reintenta si no le respondo rápido. Anotar el `update_id` en la misma transacción que los cambios es lo que evita alertas dobles.
8. **Dónde termina una transacción importa.** Lo que cambia datos va junto; lo que espera a otro servicio, como la TRM, va afuera, para no dejar una conexión ocupada.
9. **Una excepción dentro de una transacción la deja marcada para deshacerse.** Mi primera idea fue lanzar una excepción al pasar de 5 alertas. Eso habría deshecho también la anotación del mensaje, y Telegram lo habría reintentado. Lo cambié por un resultado vacío (`OptionalInt`), sin excepción.
10. **Una prueba que pasa no prueba nada hasta verla fallar.** La de concurrencia pasaba aunque quitara el bloqueo. Solo al verla fallar sin ningún bloqueo supe que de verdad vigila el límite.
11. **Guardar y avisar no se pueden hacer «a la vez».** La base y RabbitMQ son dos sistemas distintos: no hay una transacción que cubra los dos. El patrón *outbox* lo resuelve guardando primero el aviso como pendiente, encolándolo después y reintentando los que se queden pendientes.
12. **Un servicio de apoyo no debe tumbar el principal.** Si Redis o RabbitMQ se caen, el bot sigue respondiendo, aunque sea más lento o sin límite. Cada fallo de esos tiene su prueba.
13. **Con mensajes asíncronos, las pruebas también esperan.** Antes la respuesta salía antes de que el webhook terminara; ahora sale después, por la cola. Las pruebas esperan con Awaitility a que llegue, y para decir «llegó solo una» esperan además un momento para ver que no llegue otra.
14. **Publicar también es parte del diseño.** Pensé desde el código qué tenía que hacer yo a mano: pegar la dirección de Neon tal cual, que el bot se registre solo en Telegram y que Render genere las claves internas. Así, publicar fue pegar 4 valores.
15. **Lo que se prueba y lo que corre no siempre es igual.** Las pruebas usan RabbitMQ, pero el plan gratis de CloudAMQP ahora es de LavinMQ. Habla el mismo protocolo, así que lo comprobé en vivo con un aviso real antes de darlo por bueno.
16. **Un horario de GitHub no es una alarma de reloj.** GitHub retrasa o se salta las tareas programadas cuando está ocupado. En este repositorio fue peor: GitHub marcaba el horario como activo, pero no lo lanzó ni una vez en dos días (ni a las 8:05 ni en los horarios nuevos). Ahora lo lanza **cron-job.org**, que es gratis y llama a la hora exacta, y GitHub queda de respaldo. Como la revisión nunca repite un aviso, que corran los dos no hace daño.
17. **Dejar que espere quien sabe esperar.** El bot dormido tarda entre 30 y 50 segundos en despertar. cron-job.org espera máximo 30 y, con el bot dormido, Render le respondía al instante con una página de error de 223 KB, más de los 64 KB que cron-job.org acepta: por eso marcaba «salida demasiado grande» y ni siquiera lo despertaba. GitHub Actions sí espera (hasta 2 minutos, con 6 intentos). Ahora cron-job.org solo le pide a GitHub que corra el flujo, a la hora exacta, con un token limitado a ese repositorio y al permiso de Actions; GitHub responde `204` al instante y arranca en segundos.
18. **Medir antes de arreglar.** Una prueba de la revisión tardó 22 de los 30 segundos que espera cron-job.org e iba a dejar conexiones listas al arrancar. Antes de eso, la revisión empezó a devolver cuántos milisegundos tarda cada parte (`tiemposMs`). Medida igual que la corre cron-job.org, despertando el bot 7 minutos antes, tardó **2,1 segundos** (1,4 en la base, que estaba dormida en Neon), y con el bot caliente **0,36**. El arreglo no hacía falta.
19. **Leer el detalle antes de culpar al código.** Primero creí que cron-job.org rechazaba la respuesta del bot y la cambié a `204 No Content` (el JSON con resultados sale ahora solo con `?detalle=si`). Siguió fallando. Al probar la misma tarea con el bot despierto y con él dormido, se vio que solo fallaba dormido: el problema era la página de Render, no la respuesta del bot.
20. **Un servicio gratis también vence por falta de uso.** Que todo funcione no significa que todo se esté usando. Antes de elegir un plan gratis, ahora miro qué pasa si nadie lo usa durante semanas.

## Problemas que tuve y cómo los resolví

| Problema | Por qué pasaba | Cómo lo resolví |
| --- | --- | --- |
| Las pruebas del cliente de Telegram fallaban con «Se ha anulado una conexión establecida». | El cliente HTTP de Java intenta pasar a HTTP/2 en conexiones sin cifrar, y el servidor de prueba cortaba esa conexión cuando el envío llevaba datos. | Fijé el cliente en HTTP/1.1, que es lo que usan estas dos APIs. |
| Al quitar el `FOR UPDATE` la prueba de concurrencia seguía pasando. | El `INSERT … ON CONFLICT DO UPDATE` del usuario ya bloqueaba su fila hasta el final de la transacción, así que el bloqueo existía por otro lado. | Reforcé la prueba (10 chats × 12 alertas al mismo tiempo) y quité también ese otro bloqueo: ahí falló. Dejé el `FOR UPDATE` explícito para no depender de un efecto secundario. |
| La caché volvía a llamar a datos.gov.co aunque ya tenía las TRM. | Si la API devolvía menos TRM de las pedidas, la caché lo tomaba como incompleto. Pero eso significaba que la API no tenía más. | La caché pide siempre 40; si guardó menos de 40, esas son todas las que hay y no vuelve a llamar. |
| Leer la cola de fallidos daba «la clase no está en los paquetes de confianza». | El convertidor JSON de RabbitMQ no confía en ninguna clase si no se le dice. | Le dije que confíe solo en `com.visagtrm.mensajeria`. Es más seguro que confiar en todo. |
| El secreto que generaba Render no le habría servido a Telegram. | Render genera valores en base64, con `+`, `/` y `=`, y Telegram solo acepta letras, números, `_` y `-` en el secreto del webhook. | El bot le da a Telegram la huella SHA-256 del secreto, en hexadecimal, y compara contra esa misma huella. |
| Al subir el registro del webhook, el CI frenó el cambio: las ramas cubiertas bajaron a 89 %. | Los casos nuevos (sin token, sin secreto, respuesta vacía de Telegram) no tenían prueba. | Agregué esas pruebas en vez de bajar el mínimo. |
| El plan gratis de CloudAMQP me dio LavinMQ y no RabbitMQ. | La empresa cambió su plan gratis a su propio servidor de colas. | LavinMQ habla AMQP 0-9-1 como RabbitMQ: el código no cambió. Lo verifiqué en vivo con un aviso real. |
| La revisión programada nunca corrió sola (15 y 16 de diciembre de 2026). | GitHub marcaba el horario como activo, pero no lo lanzó ni una vez, ni a las 8:05 ni a las 7:17 y 1:17. GitHub no garantiza los horarios programados. | cron-job.org lanza la revisión a las 7:17 y 1:17 con `POST` y la clave en el encabezado `X-Clave-Tareas`, y otra tarea despierta el bot 7 minutos antes, porque cron-job.org solo espera 30 segundos. GitHub Actions queda de respaldo. |
| cron-job.org marcaba cada revisión y cada intento de despertar como «Fallido (salida demasiado grande)» (17 al 19 de diciembre de 2026). | Con el bot dormido, Render le respondía a cron-job.org al instante con una página de error de 223 KB, y cron-job.org solo lee 64 KB; con el bot despierto, las mismas tareas salían bien. | cron-job.org lanza el flujo de GitHub Actions por su API (`workflow_dispatch`) y GitHub, que sí espera a que el bot despierte, hace la llamada. Ya no hace falta la tarea de despertar. |
| Algunas corridas de GitHub Actions fallaron al descargar dependencias. | Maven Central respondió `429` (demasiadas peticiones). Era un bloqueo pasajero de su lado. | Repetir la corrida. |
| Upstash avisó que iba a archivar la base de Redis por falta de uso (30 de diciembre de 2026). | La revisión diaria iba directo a datos.gov.co y no pasaba por Redis: solo lo usaban los mensajes, y nadie le había escrito al bot en semanas. | La revisión ahora deja en Redis la TRM que trae. Guarda las 40 y no solo las 3 que necesita, porque con menos de 40 la caché entiende que no hay más y `/historial` saldría incompleto. |
| Una prueba del registro en Telegram fallaba a veces, solo al correr todas juntas. | Esperaba la respuesta medio segundo, y la primera petición tarda más mientras Java termina de cargar. | Dejé el medio segundo solo en la prueba que mide demoras; las demás esperan hasta 5 segundos. |
| Mi computador no tiene Docker. | Las pruebas con PostgreSQL, Redis y RabbitMQ reales necesitan Docker. | Las marqué para que se salten sin Docker (`disabledWithoutDocker`). GitHub Actions sí tiene Docker y las corre siempre. |

## Autor

Stiven Triana, estudiante de Ingeniería de Sistemas. Más proyectos en [mi portafolio](https://stiven-triana-dev.github.io/).
