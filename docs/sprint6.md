# Sprint 6 – Rutas: Dijkstra, A* y A* mejorado (investigación)

## Pregunta

¿Se puede encontrar la ruta más rápida para un camión en Santo Domingo revisando menos calles que Dijkstra
y A*, sin perder la ruta óptima?

## Respuesta corta

Sí. En 1000 viajes al azar, el A* mejorado revisó **84,7 % menos cruces que Dijkstra** y **67,1 % menos que A***,
y siempre encontró una ruta igual de rápida.

## El mapa como grafo

`mapa/ExtraerCalles.java` saca las calles del archivo de OpenStreetMap (sin internet):

- **11 539 nodos:** los cruces.
- **29 123 aristas:** los tramos de calle, con sus metros y segundos. Una calle de un sentido tiene una sola arista.
- **El costo es el tiempo**, no la distancia. Se estima con el tipo de vía (por ejemplo, 45 km/h en una avenida
  principal y 25 km/h en una calle de barrio) o con el límite de velocidad, si es menor.

## Los tres algoritmos

Comparten el mismo motor (`Buscador`) y la misma cola. Solo cambia cómo estiman lo que falta para llegar:

| Algoritmo | Cómo estima lo que falta | En palabras simples |
|---|---|---|
| Dijkstra | No estima (0) | Busca en todas las direcciones, como una mancha de agua |
| A* | Línea recta a la velocidad máxima | Sabe hacia dónde queda el destino, pero es muy optimista |
| A* mejorado | Tiempos reales hacia 32 puntos de referencia | Ya conoce las calles lentas y los desvíos |

**Por qué la ruta sigue siendo la óptima:** la estimación nunca pasa del tiempo real (heurística admisible).
Se comprueba en la prueba `laEstimacionNuncaSePasaDeLoReal`.

### Qué es propio y qué no

Los puntos de referencia son una técnica conocida, **ALT** (*A\*, Landmarks and Triangle inequality*), de Goldberg y
Harrelson (2005). No se debe presentar como un invento nuevo. El aporte de este trabajo es:

1. Implementarla desde cero y aplicarla a las calles de Santo Domingo.
2. Combinarla con la línea recta y usar, en cada viaje, solo las 8 referencias que más ayudan.
3. Medir cuántas referencias convienen en esta ciudad.
4. Usarla en un sistema real: elegir qué camión llega antes y mostrarle el camino al chofer.

## Experimento

- 1000 viajes al azar, siempre los mismos (semilla 42), con más de 300 m en línea recta.
- 7 repeticiones por viaje y se toma la mediana. En cada una cambia qué algoritmo va primero.
- Los parámetros se eligieron con **otros** 1000 viajes (semilla 7), para no favorecer el resultado.
- Computadora: Windows 11, 12 núcleos, Java 21.

| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano | Percentil 95 |
|---|---|---|---|---|
| Dijkstra | 6002 | — | 982 µs | 1834 µs |
| A* | 2794 | 53,5 % menos | 518 µs | 2062 µs |
| **A* mejorado** | **920** | **84,7 % menos** | **249 µs** | **1225 µs** |

Rutas distintas a la óptima: **0 de 1000** en los dos casos. Tablas por distancia y por número de referencias en
`docs/experimento-rutas/resultados.md`; datos de cada viaje en `viajes.csv`.

### Lo que también hay que contar

- **Revisar menos no siempre es tardar menos.** El mejorado revisó menos cruces que A* en 999 viajes (empató en 1),
  pero fue más rápido en 882: cada estimación cuesta más trabajo.
- **A* simple pierde su ventaja de tiempo en los viajes largos:** 1506 µs frente a 1598 µs de Dijkstra.
- **El mejorado tiene un precio:** 165 ms de preparación al arrancar y 5,9 MB de memoria. Si cambian las calles o las
  velocidades, hay que recalcular.
- **Los tres son rápidos en esta ciudad** (unos 2 ms o menos en casi todos los viajes). La diferencia importaría más
  con un mapa grande o con muchas consultas a la vez.
- **Los cruces revisados son la medida más confiable:** no dependen de la computadora. Los tiempos sí varían.

## Dónde se usa en PediRuta

- **Asignación:** `AsignacionPorTiempoDeRuta` elige, dentro de la zona, el camión que llega antes por las calles.
  Reemplazó a la regla de línea recta gracias al patrón Strategy.
- **Chofer:** ve en el mapa el camino al cliente, con minutos y kilómetros.
- **Pestaña Rutas (administrador):** compara los tres algoritmos en el viaje que elijas y dibuja lo que revisó cada uno.
- **Simulador:** los camiones ahora siguen calles reales (`simulador/recorridos.txt`).

## Cómo repetirlo

- `experimento-rutas.cmd`: repite el experimento y reescribe `docs/experimento-rutas/`.
- `probar.cmd`: todas las pruebas, incluido el experimento.
- `java -Xmx1g mapa/ExtraerCalles.java`: vuelve a sacar las calles (solo si cambia el mapa).

## Límites conocidos

- **Las velocidades son estimadas**, no medidas, y no hay tráfico ni hora pico.
- **No se consideran los giros prohibidos** ni el tiempo en semáforos.
- **La ruta empieza y termina en el cruce más cercano**, no en la puerta exacta.
- **No se comparó con GraphHopper**, que estaba en el plan inicial: es otro programa, con otras velocidades y otra
  estructura de datos, así que los tiempos no serían comparables. Queda como trabajo futuro.

## Referencias

- Dijkstra, E. W. (1959). A note on two problems in connexion with graphs. *Numerische Mathematik*, 1, 269–271.
- Hart, P. E., Nilsson, N. J. y Raphael, B. (1968). A formal basis for the heuristic determination of minimum cost
  paths. *IEEE Transactions on Systems Science and Cybernetics*, 4(2), 100–107.
- Goldberg, A. V. y Harrelson, C. (2005). Computing the shortest path: A* search meets graph theory. *SODA '05*, 156–165.
- Calles: © colaboradores de OpenStreetMap, licencia ODbL.
