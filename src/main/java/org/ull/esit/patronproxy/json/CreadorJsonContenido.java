package org.ull.esit.patronproxy.cliente.json;

import org.ull.esit.patronproxy.modelo.Contenido;

/** Crea el JSON de un contenido a partir de lo que introduce el profesor. */
public class CreadorJsonContenido {

    public String crear(int id, String titulo, boolean isPhoto, String body) {
        return "{\n"
                + "  \"id\": " + id + ",\n"
                + "  \"titulo\": " + cadena(titulo) + ",\n"
                + "  \"isPhoto\": " + isPhoto + ",\n"
                + "  \"body\": " + cadena(body) + "\n"
                + "}";
    }

    public String crear(Contenido contenido) {
        return crear(contenido.getId(), contenido.getTitulo(), contenido.isPhoto(), contenido.getBody());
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
