package ec.pediruta.rutas;

/**
 * Montículo binario de nodos ordenados por prioridad, que permite bajar la prioridad de un
 * nodo que ya está dentro. Los tres algoritmos usan esta misma cola: así la comparación mide
 * el algoritmo y no la estructura de datos.
 */
final class ColaPrioridad {

    private final int[] monticulo;
    private final int[] posicion; // 0 = no está en la cola
    private final double[] prioridad;
    private int tamano;

    ColaPrioridad(int nodos) {
        monticulo = new int[nodos + 1];
        posicion = new int[nodos];
        prioridad = new double[nodos];
    }

    boolean vacia() {
        return tamano == 0;
    }

    void vaciar() {
        for (int i = 1; i <= tamano; i++) {
            posicion[monticulo[i]] = 0;
        }
        tamano = 0;
    }

    void ponerOBajar(int nodo, double valor) {
        int i = posicion[nodo];
        if (i == 0) {
            i = ++tamano;
        }
        prioridad[nodo] = valor;
        while (i > 1 && prioridad[monticulo[i / 2]] > valor) {
            colocar(monticulo[i / 2], i);
            i /= 2;
        }
        colocar(nodo, i);
    }

    int sacarMenor() {
        int menor = monticulo[1];
        posicion[menor] = 0;
        int ultimo = monticulo[tamano--];
        if (tamano > 0) {
            int i = 1;
            while (2 * i <= tamano) {
                int hijo = 2 * i;
                if (hijo < tamano && prioridad[monticulo[hijo + 1]] < prioridad[monticulo[hijo]]) {
                    hijo++;
                }
                if (prioridad[monticulo[hijo]] >= prioridad[ultimo]) {
                    break;
                }
                colocar(monticulo[hijo], i);
                i = hijo;
            }
            colocar(ultimo, i);
        }
        return menor;
    }

    private void colocar(int nodo, int i) {
        monticulo[i] = nodo;
        posicion[nodo] = i;
    }
}
