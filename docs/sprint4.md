# Sprint 4 – Seguridad, logs y manejo de errores (Unidad 2)

## Qué se agregó

| Historia | Dónde está |
|---|---|
| Ingresar con usuario y contraseña | `seguridad/AuthController`, `AuthService`, `frontend/.../Login.jsx` |
| Token JWT firmado (HS256), válido 8 horas | `ServicioJwt`, `ConfiguracionSeguridad` |
| Permisos según el rol | `ConfiguracionSeguridad` |
| El chofer solo opera su camión | `Sesion.exigirCamionPropio` |
| Cada tienda ve solo sus pedidos | `PedidoService.listar` y `obtener`, columna `creado_por` |
| WebSocket con token y mensajes según el rol | `tiemporeal/Destinatarios`, `CanalEventos` |
| Bloqueo de 5 minutos tras 5 intentos fallidos | `IntentosLogin` |
| Código de traza por petición (`X-Trace-Id`) | `comun/FiltroTraza` |
| Registro de auditoría | `comun/Auditoria`, `logback-spring.xml` |
| Errores claros en JSON (400, 401, 403, 404, 429, 503) | `comun/ManejadorErrores` |

## Usuarios de demostración

| Usuario | Contraseña | Rol |
|---|---|---|
| `admin` | `admin123` | Administración: ve todo |
| `bodega` | `bodega123` | Bodega: prepara pedidos, stock y mapa |
| `juan`, `ana`, `luis`, `carlos` | `chofer123` | Chofer: solo su camión |
| `tienda`, `despensa` | `cliente123` | Cliente: compra y ve solo lo suyo |

La sesión es por pestaña del navegador: se puede tener la bodega en una y un chofer en otra.

## Cómo funciona

1. El usuario envía su clave. El servidor la compara con el hash BCrypt (la clave nunca se guarda).
2. Si es correcta, recibe un token firmado con su usuario, rol y placa.
3. Cada petición lleva el token. Si alguien cambia el rol dentro del token, la firma no coincide y se rechaza.
4. El servidor no guarda sesiones, así que cualquier réplica puede validar el token (útil en el Sprint 7).

## Logs

Quedan en `backend/logs/`: `pediruta.log` (todo) y `auditoria.log` (quién hizo qué).
Si aparece un error con un código de traza, se busca ese código en los logs.

## Cómo probarlo

Doble clic en `probar.cmd`. Los resultados quedan en `pruebas-resultados/` (0 = todo bien).

## Límites conocidos

- **El puerto TCP del GPS (9090) no pide token**: alguien en la misma red podría enviar posiciones falsas.
- **Falta HTTPS**: en una red real, el token viajaría sin cifrar. También lo necesita el GPS del celular.
- **El bloqueo por intentos está en memoria**: se borra al reiniciar y no se comparte entre réplicas.
- **La clave que firma los tokens tiene un valor de desarrollo en `application.yml`**, visible en GitHub.
  En producción se define la variable `PEDIRUTA_SECRETO`.
- **Los usuarios de prueba se muestran en la pantalla de ingreso**: solo sirve para la demostración.
- **Los pedidos anteriores al login no tienen dueño**: los ven bodega y administración, no las tiendas.
