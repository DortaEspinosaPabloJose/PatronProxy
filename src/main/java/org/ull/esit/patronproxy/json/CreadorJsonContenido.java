package org.ull.esit.patronproxy.json;

import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

/** Crea el JSON de un contenido a partir de lo que introduce el profesor. */
public class CreadorJsonContenido {

    public String crear(int id, String titulo, boolean isPhoto, boolean visible, String body) {
        return "{\n"
                + "  \"id\": " + id + ",\n"
                + "  \"titulo\": " + cadena(titulo) + ",\n"
                + "  \"isPhoto\": " + isPhoto + ",\n"
                + "  \"visible\": " + visible + ",\n"
                + "  \"body\": " + cadena(body) + "\n"
                + "}";
    }

    public String crear(Contenido contenido) {
        return crear(contenido.getId(), contenido.getTitulo(), contenido.isPhoto(), contenido.isVisible(), contenido.getBody());
    }

    /** JSON de un contenido sin su body, para el listado del curso. */
    public String crearResumen(ResumenContenido resumen) {
        return "{\n"
                + "  \"id\": " + resumen.id() + ",\n"
                + "  \"titulo\": " + cadena(resumen.titulo()) + ",\n"
                + "  \"isPhoto\": " + resumen.isPhoto() + ",\n"
                + "  \"visible\": " + resumen.visible() + "\n"
                + "}";
    }

    private String cadena(String valor) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}