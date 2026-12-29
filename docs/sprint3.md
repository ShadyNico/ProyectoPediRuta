# Sprint 3 – Despacho: zonas, asignación automática y entrega

## Historias

| Historia | Descripción | Dónde |
|---|---|---|
| H11 | El cliente marca su ubicación en el mapa y el sistema detecta su zona | Pestaña **Cliente** · `GET /api/zonas/ubicar` (PostGIS `ST_Contains`) |
| H12 | Al marcar un pedido LISTO, el sistema elige camión y chofer solo | `AsignadorAutomatico` + `EstrategiaAsignacion` |
| H13 | El chofer recibe la oferta y tiene 60 s para aceptar | Pestaña **Chofer** · evento `despacho` por WebSocket |
| H14 | Si rechaza o no responde, pasa a otro chofer; si no hay camiones, espera en cola | `DespachoService`, `VigilanteOfertas` |
| H15 | El chofer marca la entrega y el camión queda libre | `POST /api/despachos/{id}/entregar` |
| H16 | El mapa muestra las zonas y los pedidos activos | Pestaña **Mapa** · `GET /api/zonas` (GeoJSON) |

## Flujo completo

```
Cliente marca ubicación ──► PostGIS: ¿qué zona? ──► pedido PENDIENTE (Zona Norte)
Bodega: Preparar ──► Marcar LISTO
   └─(evento PedidoListo, después del commit)──► AsignadorAutomatico
        └─ Estrategia elige camión ──► oferta al chofer (60 s) ──► WebSocket "despacho"
             ├─ Acepta   ──► pedido EN_CAMINO, camión EN_RUTA
             │      └─ Entregado ──► pedido ENTREGADO, camión LIBRE ──► atiende la cola
             ├─ Rechaza  ──► se ofrece a otro camión (no al mismo por 5 min)
             └─ 60 s sin respuesta ──► VigilanteOfertas la vence ──► otro camión
   Sin camión libre ──► SIN_CHOFER: cola FIFO, revisada cada 5 s
```

## Zonas con PostGIS

Las zonas son polígonos en la tabla `zona` (columna `geometry(Polygon, 4326)` con índice GIST). La consulta clave:

```sql
SELECT nombre FROM zona
WHERE ST_Contains(geom, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326));
```

| Zona | Color | Franja (latitud) |
|---|---|---|
| Norte | azul | al norte de −0,245 |
| Centro | morado | entre −0,265 y −0,245 |
| Sur | verde | al sur de −0,265 |

Para cambiar una zona (por ejemplo, dibujarla siguiendo barrios reales):

```sql
UPDATE zona SET geom = ST_GeomFromText('POLYGON((lon lat, lon lat, ..., primer punto))', 4326)
WHERE nombre = 'Norte';
```

Si el punto queda fuera de todas las zonas, el pedido se rechaza con "fuera del área de reparto".

## Patrón Strategy: cómo se elige el camión

`EstrategiaAsignacion` es la interfaz; `AsignacionPorZonaYCercania` es la regla actual:

1. Camión de la **misma zona** del cliente.
2. El **más cercano** en línea recta (Haversine) desde su última posición GPS.
3. El que **menos entregas** lleva hoy.
4. El de **menor capacidad** que alcance para el peso del pedido.

Solo son candidatos los camiones **en turno, libres y con capacidad suficiente**. En el Sprint 6 se agrega otra estrategia que usa la distancia real por las calles (A*), sin tocar `DespachoService` (principio abierto/cerrado).

## Concurrencia (otra vez el tema 1.2)

| Choque | Qué lo evita |
|---|---|
| Dos pedidos LISTO al mismo tiempo eligen el mismo camión | `@Version` en `Camion`: el segundo reintenta y elige otro |
| El chofer pulsa "Aceptar" justo cuando vence la oferta | `@Version` en `Despacho`: solo una de las dos operaciones gana |
| La bodega marca LISTO y la asignación falla | El aviso sale después del commit; si falla, la cola lo vuelve a intentar a los 5 s |

## Endpoints nuevos

| Método | Ruta | Qué hace |
|---|---|---|
| GET | `/api/zonas` | Zonas en GeoJSON |
| GET | `/api/zonas/ubicar?lat=..&lon=..` | `{"zona":"Norte"}` o 400 si está fuera |
| GET | `/api/camiones` | Flota: placa, chofer, zona, capacidad, turno, estado |
| PUT | `/api/camiones/{placa}/turno` | `{"enTurno": true}` |
| GET | `/api/camiones/{placa}/despacho` | Oferta o entrega actual (204 si no tiene) |
| GET | `/api/despachos` | Ofertas y entregas activas |
| POST | `/api/despachos/{id}/aceptar` · `/rechazar` · `/entregar` | `{"placa": "PBA-1234"}` |

`POST /api/pedidos` ahora exige `lat` y `lon`.

## Flota inicial

| Placa | Chofer | Zona | Capacidad | Turno |
|---|---|---|---|---|
| PBA-1234 | Juan Pérez | Norte | 1500 kg | Sí |
| PBC-5678 | Ana Toapanta | Centro | 1200 kg | Sí |
| PBD-9012 | Luis Mora | Sur | 1500 kg | Sí |
| PBE-3456 | Carlos Vera | Norte | 800 kg | No |

## Cómo probarlo

1. Reinicia el backend: crea las tablas `zona`, `camion` y `despacho` y carga zonas y flota.
2. Enciende el simulador (`java simulador/SimuladorGps.java`) para que la cercanía use posiciones reales.
3. **Cliente:** toca el mapa en el norte de la ciudad, confirma un pedido. Debe decir "Zona Norte".
4. **Bodega:** Empezar a preparar → marcar productos → Marcar pedido como listo. Debe decir "Ofrecido a Juan Pérez (PBA-1234)".
5. **Chofer** (otra ventana): placa PBA-1234. Aparece la oferta con la cuenta regresiva. Acepta → la bodega muestra "En camino". Marca entregado.
6. **Rechazo:** repite y pulsa Rechazar: el pedido pasa a otro camión (otra zona).
7. **Vencimiento:** repite y no respondas: a los 60 s (máx. 65) pasa a otro camión.
8. **Cola:** saca de turno a todos los choferes y marca un pedido LISTO: queda "Sin camión libre". Pon a uno en turno: se le ofrece al instante.

## Experimento sugerido

Con varios pedidos listos a la vez (por ejemplo 10) y 3 camiones: ¿cuánto tarda cada pedido en tener chofer? ¿Cuántos conflictos de `@Version` hubo (`/api/metricas/concurrencia`)? Comparar la regla actual con una que solo use la zona.
