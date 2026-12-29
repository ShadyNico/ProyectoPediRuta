# Sprint 5 – Servicios separados con RabbitMQ y RPC (Unidad 3)

## Qué cambió

El backend era un solo programa. Ahora son tres, cada uno con su propia base de datos:

| Servicio | Carpeta | Puerto | Base | Se encarga de |
|---|---|---|---|---|
| Pedidos | `backend` | 8080 | `pediruta` | Login, inventario, pedidos, zonas, GPS y WebSocket |
| Despacho | `servicio-despacho` | 8081 | `pediruta_despacho` | Camiones, turnos, ofertas y entregas |
| Notificaciones | `servicio-notificaciones` | 8082 | `pediruta_notificaciones` | Avisos de la campana |

Ningún servicio lee las tablas de otro. Se hablan de dos maneras:

| | RPC (OpenFeign) | Cola (RabbitMQ) |
|---|---|---|
| Se parece a | Una llamada telefónica: espero la respuesta | Un mensaje de WhatsApp: lo dejo y sigo |
| Se usa para | Aceptar y entregar un pedido | Avisar que un pedido está listo o cambió |
| Si el otro está apagado | Falla al momento, con error 503 | El mensaje espera |
| Por qué | El camión no puede salir sin confirmación | Nadie tiene que esperar un aviso |

## El recorrido de un pedido

1. La bodega marca **LISTO**. Pedidos guarda el cambio y el evento en la misma transacción.
2. El evento viaja por RabbitMQ. Despacho elige un camión y crea la oferta de 60 segundos.
3. Despacho avisa por la cola. La bodega ve a quién se ofreció y el chofer recibe el aviso.
4. El chofer acepta. Despacho llama por **RPC** a Pedidos, que pasa el pedido a EN_CAMINO.
5. Al entregar, otra llamada RPC lo cierra. Notificaciones avisa a la tienda y a la bodega.

## Qué pasa cuando algo falla

| Falla | Qué hace el sistema | Dónde está |
|---|---|---|
| RabbitMQ apagado | Los eventos esperan en la tabla `evento_salida` y se envían al volver | `BandejaSalida` |
| Un mensaje se pierde | Cada 15 s Despacho le pregunta a Pedidos qué falta | `VigilanteOfertas.conciliar` |
| Un mensaje llega dos veces | Se reconoce y no se repite (idempotencia) | `DespachoService.recibir`, `NotificacionService.guardar` |
| Un mensaje falla 3 veces | Va a la cola `pediruta.muertos` y no frena a los demás | `Topologia` |
| Pedidos apagado al aceptar | Error 503, la oferta sigue abierta y se puede reintentar | `PedidosRpc`, `DespachoService.aceptar` |
| Se pierde la respuesta del RPC | La conciliación pone al día a Despacho | `DespachoService.registrarSalida` |
| Notificaciones apagado | Todo sigue; los avisos llegan al encenderlo | Colas duraderas |

El código de traza viaja en el RPC y en los mensajes: el mismo código aparece en los logs de los tres servicios.

## Cómo verlo

- `iniciar.cmd`: arranca todo.
- http://localhost:15672: panel de RabbitMQ (usuario `pediruta`, clave `pediruta`), pestaña **Queues**.
- **Demostración para clase:** cierra la ventana de Notificaciones, haz un pedido, mira en el panel cómo
  el mensaje queda esperando y vuelve a abrirla con `iniciar-servicio.cmd servicio-notificaciones`.

## Cómo probarlo

Cierra PediRuta y haz doble clic en `probar.cmd`. Resultados en `pruebas-resultados/` (0 = todo bien).

## Resultados (29 de diciembre de 2026)

| Prueba | Resultado |
|---|---|
| Automáticas (Pedidos 60, Despacho 23, Notificaciones 8) | 91 de 91 |
| Seguridad contra el sistema real (Sprint 4) | 54 de 54 |
| Servicios con fallos provocados (Sprint 5) | 28 de 28 |

De que la bodega empieza a preparar a que el chofer recibe la oferta: 807 ms en la corrida de las 18:21.

## Límites conocidos

- **Las tres bases están en el mismo PostgreSQL**: son independientes, pero si ese contenedor cae, caen todas.
- **El historial de ofertas anterior no se copió** a la base nueva. Las tablas viejas `camion` y `despacho` siguen
  en la base `pediruta`, sin uso. Los pedidos listos o en camino sí se recuperan solos.
- **Los avisos de la bodega son compartidos**: si una persona los lee, quedan leídos para todas.
- **El bloqueo de RPC no tiene cortacircuitos** todavía: se agrega en el Sprint 7.
- **Los turnos de los camiones vuelven a su valor inicial** la primera vez que arranca el servicio nuevo.
