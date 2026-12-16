package org.ull.esit.patronproxy.modelo;

/** Contenido de imagen: el body es el nombre del fichero de la imagen. */
public class Imagen extends Contenido {

    public Imagen(int id, String titulo, String body, boolean visible) {
        super(id, titulo, body, visible);
    }

    @Override
    public boolean isPhoto() {
        return true;
    }
}