package ec.pediruta.rutas;

/**
 * Dijkstra (1959): no sabe hacia dónde queda el destino, así que se expande en todas las
 * direcciones, como una mancha de agua. Es la referencia para comparar.
 */
public final class Dijkstra extends Buscador {

    public Dijkstra(Grafo grafo) {
        super(grafo);
    }

    @Override
    public String nombre() {
        return "Dijkstra";
    }

    @Override
    protected Heuristica heuristica(int origen, int destino) {
        return nodo -> 0;
    }
}
