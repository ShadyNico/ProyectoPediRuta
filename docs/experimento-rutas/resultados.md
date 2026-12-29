# Resultados del experimento de rutas

Mapa: 11539 cruces y 29123 tramos de calle. Viajes: 1000 al azar (semilla 42), 7 repeticiones.

Computadora: Windows 11, 12 núcleos, Java 21.0.12.1.

## Comparación general

Viajes: 1000

| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano (µs) | Percentil 95 (µs) | Rutas distintas a Dijkstra |
|---|---|---|---|---|---|
| Dijkstra | 6002 | — | 982 | 1834 | 0 |
| A* | 2794 | 53.5 % menos | 518 | 2062 | 0 |
| A* mejorado | 920 | 84.7 % menos | 249 | 1225 | 0 |

El A* mejorado necesita una preparación de 165 ms al arrancar y 5.9 MB de memoria.

## Viajes cortos (menos de 3 km en línea recta)

Viajes: 258

| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano (µs) | Percentil 95 (µs) | Rutas distintas a Dijkstra |
|---|---|---|---|---|---|
| Dijkstra | 2312 | — | 279 | 864 | 0 |
| A* | 809 | 65.0 % menos | 155 | 460 | 0 |
| A* mejorado | 294 | 87.3 % menos | 86 | 335 | 0 |

## Viajes medianos (3 a 7 km)

Viajes: 553

| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano (µs) | Percentil 95 (µs) | Rutas distintas a Dijkstra |
|---|---|---|---|---|---|
| Dijkstra | 6536 | — | 1065 | 1700 | 0 |
| A* | 2757 | 57.8 % menos | 618 | 1605 | 0 |
| A* mejorado | 888 | 86.4 % menos | 301 | 988 | 0 |

## Viajes largos (más de 7 km)

Viajes: 189

| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano (µs) | Percentil 95 (µs) | Rutas distintas a Dijkstra |
|---|---|---|---|---|---|
| Dijkstra | 9478 | — | 1598 | 2126 | 0 |
| A* | 5612 | 40.8 % menos | 1506 | 2849 | 0 |
| A* mejorado | 1867 | 80.3 % menos | 610 | 1834 | 0 |

## ¿Cuántos puntos de referencia conviene usar?

Se probó con OTROS viajes (semilla 7), no con los de la comparación: si se ajustaran los parámetros con los mismos datos que se reportan, el resultado saldría favorecido.

| Referencias | Usadas por viaje | Cruces revisados (promedio) | Tiempo mediano (µs) | Preparación (ms) | Memoria (MB) |
|---|---|---|---|---|---|
| 2 | 2 | 1592 | 294 | 12 | 0.4 |
| 4 | 4 | 1156 | 225 | 14 | 0.7 |
| 8 | 4 | 1077 | 214 | 30 | 1.5 |
| 8 | 8 | 901 | 228 | 29 | 1.5 |
| 16 | 4 | 1110 | 230 | 59 | 3.0 |
| 16 | 8 | 931 | 146 | 54 | 3.0 |
| 16 | 16 | 783 | 205 | 55 | 3.0 |
| 32 | 8 | 828 | 263 | 95 | 5.9 |
| 32 | 32 | 573 | 197 | 95 | 5.9 |
