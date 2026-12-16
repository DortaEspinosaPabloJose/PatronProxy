package org.ull.esit.patronproxy.modelo;

/** Contenido de texto: el body es el texto completo. */
public class Texto extends Contenido {

    public Texto(int id, String titulo, String body, boolean visible) {
        super(id, titulo, body, visible);
    }

    @Override
    public boolean isPhoto() {
        return false;
    }
}