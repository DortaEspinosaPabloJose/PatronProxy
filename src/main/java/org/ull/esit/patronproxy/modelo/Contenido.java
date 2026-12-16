package org.ull.esit.patronproxy.modelo;

import java.util.Objects;

/** Una entrada de contenido del curso. */
public abstract class Contenido {

    private final int id;
    private final String titulo;
    private final String body;

    protected Contenido(int id, String titulo, String body) {
        this.id = id;
        this.titulo = Objects.requireNonNull(titulo, "titulo");
        this.body = Objects.requireNonNull(body, "body");
    }

    public int getId() {
        return id;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getBody() {
        return body;
    }

    /** Valor del campo isPhoto en el JSON. */
    public abstract boolean isPhoto();
}
