package org.ull.esit.patronproxy.modelo;

/** Contenido de texto: el body es el texto completo. */
public class Texto extends Contenido {

    public Texto(int id, String titulo, String body) {
        super(id, titulo, body);
    }

    @Override
    public boolean isPhoto() {
        return false;
    }
}
