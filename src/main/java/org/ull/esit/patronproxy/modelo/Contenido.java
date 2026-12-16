package org.ull.esit.patronproxy.modelo;

import java.util.Objects;

/** Una entrada de contenido del curso. */
public abstract class Contenido {

    private final int id;
    private final String titulo;
    private final String body;
    private final boolean visible;

    protected Contenido(int id, String titulo, String body, boolean visible) {
        this.id = id;
        this.visible = visible;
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

    /** Si es false, el contenido existe pero el alumnado no puede verlo. */
    public boolean isVisible() {
        return visible;
    }

    /** Valor del campo isPhoto en el JSON. */
    public abstract boolean isPhoto();
}