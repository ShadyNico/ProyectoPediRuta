package ec.pediruta.rutas;

/**
 * Estima cuántos segundos faltan desde un nodo hasta el destino. Es lo ÚNICO en que se
 * diferencian los tres algoritmos.
 *
 * Regla de oro: nunca puede estimar de más. Si promete menos o igual que lo real, la primera
 * ruta que llega al destino es la mejor. Si estima 0 no ayuda nada (eso es Dijkstra); mientras
 * más se acerque a lo real, menos calles hay que revisar.
 */
@FunctionalInterface
interface Heuristica {

    double segundosHastaDestino(int nodo);
}
