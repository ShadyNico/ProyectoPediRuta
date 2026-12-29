package ec.pediruta.rutas;

/**
 * A* (Hart, Nilsson y Raphael, 1968): estima lo que falta con la línea recta hasta el destino,
 * recorrida a la velocidad máxima del mapa. Nunca estima de más, pero es muy optimista: casi
 * ninguna calle va recto ni a esa velocidad, y por eso todavía revisa bastante de más.
 */
public final class AEstrella extends Buscador {

    public AEstrella(Grafo grafo) {
        super(grafo);
    }

    @Override
    public String nombre() {
        return "A*";
    }

    @Override
    protected Heuristica heuristica(int origen, int destino) {
        return nodo -> grafo.metrosEntre(nodo, destino) / grafo.velocidadMaxima;
    }
}
