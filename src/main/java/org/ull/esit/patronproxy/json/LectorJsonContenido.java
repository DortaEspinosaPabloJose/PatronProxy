package org.ull.esit.patronproxy.json;

import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.Imagen;
import org.ull.esit.patronproxy.modelo.ResumenContenido;
import org.ull.esit.patronproxy.modelo.Texto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Convierte el JSON de un contenido en un objeto {@link Texto} o {@link Imagen}.
 * Solo admite un objeto plano con valores String, int o bool, que es lo que necesita el modelo.
 */
public class LectorJsonContenido {

    /** @throws IllegalArgumentException si el JSON está mal formado o le faltan campos */
    public Contenido leer(String json) {
        Map<String, Object> campos = new Analizador(json).leerObjeto();
        int id = campo(campos, "id", Integer.class);
        String titulo = campo(campos, "titulo", String.class);
        boolean isPhoto = campo(campos, "isPhoto", Boolean.class);
        String body = campo(campos, "body", String.class);
        boolean visible = visible(campos);
        return isPhoto ? new Imagen(id, titulo, body, visible) : new Texto(id, titulo, body, visible);
    }

    /** Los contenidos guardados antes de existir este campo se consideran visibles. */
    private boolean visible(Map<String, Object> campos) {
        return !campos.containsKey("visible") || campo(campos, "visible", Boolean.class);
    }

    /** Lee el listado del curso: un array de contenidos sin body. */
    public List<ResumenContenido> leerResumenes(String json) {
        return new Analizador(json).leerArray().stream()
                .map(campos -> new ResumenContenido(
                        campo(campos, "id", Integer.class),
                        campo(campos, "titulo", String.class),
                        campo(campos, "isPhoto", Boolean.class),
                        visible(campos)))
                .toList();
    }

    private <T> T campo(Map<String, Object> campos, String nombre, Class<T> tipo) {
        Object valor = campos.get(nombre);
        if (!tipo.isInstance(valor)) {
            throw new IllegalArgumentException("El campo '" + nombre + "' falta o no es de tipo "
                    + tipo.getSimpleName());
        }
        return tipo.cast(valor);
    }

    /** Analizador descendente del texto JSON. */
    private static class Analizador {
        private final String texto;
        private int pos = 0;

        Analizador(String texto) {
            this.texto = texto;
        }

        Map<String, Object> leerObjeto() {
            Map<String, Object> campos = objeto();
            comprobarFinal();
            return campos;
        }

        List<Map<String, Object>> leerArray() {
            List<Map<String, Object>> objetos = new ArrayList<>();
            saltarEspacios();
            esperar('[');
            saltarEspacios();
            if (actual() == ']') {
                pos++;
            } else {
                while (true) {
                    objetos.add(objeto());
                    saltarEspacios();
                    if (actual() == ']') {
                        pos++;
                        break;
                    }
                    esperar(',');
                }
            }
            comprobarFinal();
            return objetos;
        }

        private void comprobarFinal() {
            saltarEspacios();
            if (pos != texto.length()) {
                throw error("Hay texto después del final del JSON");
            }
        }

        private Map<String, Object> objeto() {
            Map<String, Object> campos = new HashMap<>();
            saltarEspacios();
            esperar('{');
            saltarEspacios();
            if (actual() == '}') {
                pos++;
            } else {
                while (true) {
                    saltarEspacios();
                    String clave = leerCadena();
                    saltarEspacios();
                    esperar(':');
                    saltarEspacios();
                    if (campos.put(clave, leerValor()) != null) {
                        throw error("Campo repetido: " + clave);
                    }
                    saltarEspacios();
                    if (actual() == '}') {
                        pos++;
                        break;
                    }
                    esperar(',');
                }
            }
            return campos;
        }

        private Object leerValor() {
            char c = actual();
            if (c == '"') return leerCadena();
            if (texto.startsWith("true", pos)) { pos += 4; return true; }
            if (texto.startsWith("false", pos)) { pos += 5; return false; }
            if (c == '-' || (c >= '0' && c <= '9')) return leerEntero();
            throw error("Valor no admitido");
        }

        private Integer leerEntero() {
            int inicio = pos;
            if (actual() == '-') pos++;
            while (pos < texto.length() && texto.charAt(pos) >= '0' && texto.charAt(pos) <= '9') {
                pos++;
            }
            try {
                return Integer.valueOf(texto.substring(inicio, pos));
            } catch (NumberFormatException e) {
                throw error("Número entero no válido");
            }
        }

        private String leerCadena() {
            esperar('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = actual();
                pos++;
                if (c == '"') return sb.toString();
                if (c < 0x20) throw error("Carácter de control sin escapar");
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                char escape = actual();
                pos++;
                switch (escape) {
                    case '"', '\\', '/' -> sb.append(escape);
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> sb.append(leerUnicode());
                    default -> throw error("Escape no válido: \\" + escape);
                }
            }
        }

        private char leerUnicode() {
            if (pos + 4 > texto.length()) throw error("Escape \\u incompleto");
            int valor = 0;
            for (int i = 0; i < 4; i++) {
                int digito = Character.digit(texto.charAt(pos++), 16);
                if (digito < 0) throw error("Escape \\u no válido");
                valor = valor * 16 + digito;
            }
            return (char) valor;
        }

        private void saltarEspacios() {
            while (pos < texto.length() && " \t\r\n".indexOf(texto.charAt(pos)) >= 0) {
                pos++;
            }
        }

        private char actual() {
            if (pos >= texto.length()) throw error("El JSON termina antes de tiempo");
            return texto.charAt(pos);
        }

        private void esperar(char c) {
            if (actual() != c) throw error("Se esperaba '" + c + "'");
            pos++;
        }

        private IllegalArgumentException error(String mensaje) {
            return new IllegalArgumentException(mensaje + " (posición " + pos + ")");
        }
    }
}