/**
 * Sprint 4 – Seguridad (Unidad 2).
 *
 * Login con usuario y contraseña (BCrypt) que entrega un token JWT firmado (HS256).
 * Cada petición lleva "Authorization: Bearer &lt;token&gt;" y Spring Security decide
 * qué puede hacer según el rol: ADMIN, BODEGA, CHOFER o CLIENTE.
 *
 * El token no se guarda en el servidor (sin sesión): cualquier réplica del backend
 * puede validarlo con la misma clave secreta. Eso lo hace apto para el Sprint 7 (réplicas).
 */
package ec.pediruta.seguridad;
