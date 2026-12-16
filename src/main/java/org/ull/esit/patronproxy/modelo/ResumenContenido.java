package org.ull.esit.patronproxy.modelo;

/** Lo que se conoce de un contenido antes de cargar su body. */
public record ResumenContenido(int id, String titulo, boolean isPhoto, boolean visible) {}