package org.ull.esit.patronproxy.servidor;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.json.CreadorJsonContenido;
import org.ull.esit.patronproxy.modelo.Contenido;

import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/** Instancia servidor: guarda los contenidos del curso y los sirve por HTTP en localhost. */
public class AplicacionServidor {

    private static final int PUERTO_POR_DEFECTO = 9000;

    private static final CreadorJsonContenido creadorJson = new CreadorJsonContenido();
    private static Curso curso;

    public static void main(String[] args) throws IOException {
        int puerto = leerPuerto(args);
        curso = new CursoReal(Path.of("datos-servidor"));
        HttpServer servidorWeb;
        try {
            servidorWeb = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), puerto), 0);
        } catch (BindException e) {
            System.err.println("El puerto " + puerto + " está ocupado. Prueba con otro:");
            System.err.println("  java -cp target/patron-proxy.jar org.ull.esit.patronproxy.servidor.AplicacionServidor 9001");
            System.exit(1);
            return;
        }
        servidorWeb.createContext("/contenidos", AplicacionServidor::servirContenidos);
        servidorWeb.createContext("/imagenes/", AplicacionServidor::servirImagen);
        servidorWeb.start();
        System.out.println("Servidor disponible en http://localhost:" + puerto);
    }

    private static int leerPuerto(String[] args) {
        if (args.length == 0) {
            return PUERTO_POR_DEFECTO;
        }
        try {
            int puerto = Integer.parseInt(args[0]);
            if (puerto >= 1 && puerto <= 65535) {
                return puerto;
            }
        } catch (NumberFormatException e) {
            // Se informa abajo
        }
        System.err.println("Puerto no válido: " + args[0] + " (debe estar entre 1 y 65535)");
        System.exit(1);
        return -1;
    }

    /**
     * GET /contenidos         lista sin body (id, titulo, isPhoto)
     * GET /contenidos/{id}    contenido completo, con body
     * POST /contenidos        crea un contenido y le asigna id
     * PUT /contenidos/{id}    edita un contenido
     * DELETE /contenidos/{id} elimina un contenido
     */
    private static void servirContenidos(HttpExchange intercambio) throws IOException {
        String metodo = intercambio.getRequestMethod();
        String ruta = intercambio.getRequestURI().getPath();
        try {
            if (ruta.equals("/contenidos") && metodo.equals("GET")) {
                String json = curso.listar().stream().map(creadorJson::crearResumen)
                        .collect(Collectors.joining(",\n", "[", "]"));
                responderJson(intercambio, 200, json);
            } else if (ruta.matches("/contenidos/-?\\d+") && metodo.equals("GET")) {
                responderJson(intercambio, 200, creadorJson.crear(curso.obtener(idDe(ruta))));
            } else if (ruta.equals("/contenidos") && metodo.equals("POST")) {
                responderJson(intercambio, 201, creadorJson.crear(guardar(intercambio, null)));
            } else if (ruta.matches("/contenidos/-?\\d+") && metodo.equals("PUT")) {
                responderJson(intercambio, 200, creadorJson.crear(guardar(intercambio, idDe(ruta))));
            } else if (ruta.matches("/contenidos/-?\\d+") && metodo.equals("DELETE")) {
                curso.eliminar(idDe(ruta));
                try (intercambio) {
                    intercambio.sendResponseHeaders(204, -1);
                }
            } else {
                responderTexto(intercambio, 404, "No encontrado");
            }
        } catch (IllegalArgumentException e) {
            responderTexto(intercambio, 400, e.getMessage());
        } catch (NoSuchElementException e) {
            responderTexto(intercambio, 404, e.getMessage());
        } catch (IOException e) {
            e.printStackTrace();
            responderTexto(intercambio, 500, "Error al acceder a los ficheros");
        }
    }

    private static int idDe(String ruta) {
        return Integer.parseInt(ruta.substring(ruta.lastIndexOf('/') + 1));
    }

    /**
     * Título, tipo y nombre del fichero llegan en la query; el cuerpo de la petición
     * es el texto del contenido o los bytes de la imagen.
     */
    private static Contenido guardar(HttpExchange intercambio, Integer id) throws IOException {
        // Este tipo obliga al navegador a bloquear escrituras lanzadas desde otras webs
        if (!"application/octet-stream".equals(intercambio.getRequestHeaders().getFirst("Content-Type"))) {
            throw new IllegalArgumentException("Content-Type no admitido");
        }
        Map<String, String> query = leerQuery(intercambio.getRequestURI().getRawQuery());
        boolean isPhoto = Boolean.parseBoolean(query.get("isPhoto"));
        byte[] cuerpo = intercambio.getRequestBody().readAllBytes();
        String texto = isPhoto ? null : new String(cuerpo, StandardCharsets.UTF_8);
        String titulo = query.get("titulo");
        String nombre = isPhoto ? query.get("nombre") : null;
        return id == null
                ? curso.crear(titulo, isPhoto, texto, nombre, cuerpo)
                : curso.editar(id, titulo, isPhoto, texto, nombre, cuerpo);
    }

    private static Map<String, String> leerQuery(String query) {
        Map<String, String> parametros = new HashMap<>();
        if (query == null) {
            return parametros;
        }
        for (String par : query.split("&")) {
            String[] partes = par.split("=", 2);
            if (partes.length == 2) {
                parametros.put(URLDecoder.decode(partes[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(partes[1], StandardCharsets.UTF_8));
            }
        }
        return parametros;
    }

    /** GET /imagenes/{nombre} */
    private static void servirImagen(HttpExchange intercambio) throws IOException {
        String nombre = intercambio.getRequestURI().getPath().substring("/imagenes/".length());
        if (!intercambio.getRequestMethod().equals("GET")) {
            responderTexto(intercambio, 404, "No encontrado");
            return;
        }
        byte[] datos;
        try {
            datos = curso.obtenerImagen(nombre);
        } catch (NoSuchElementException e) {
            responderTexto(intercambio, 404, e.getMessage());
            return;
        } catch (IOException e) {
            e.printStackTrace();
            responderTexto(intercambio, 500, "Error al obtener la imagen");
            return;
        }
        String tipo = nombre.toLowerCase().endsWith(".webp") ? "image/webp"
                : URLConnection.guessContentTypeFromName(nombre.toLowerCase());
        responder(intercambio, 200, tipo, datos);
    }

    private static void responderJson(HttpExchange intercambio, int estado, String json)
            throws IOException {
        responder(intercambio, estado, "application/json; charset=utf-8",
                json.getBytes(StandardCharsets.UTF_8));
    }

    private static void responderTexto(HttpExchange intercambio, int estado, String texto)
            throws IOException {
        responder(intercambio, estado, "text/plain; charset=utf-8",
                texto.getBytes(StandardCharsets.UTF_8));
    }

    private static void responder(HttpExchange intercambio, int estado, String tipo, byte[] cuerpo)
            throws IOException {
        try (intercambio) {
            intercambio.getResponseHeaders().set("Content-Type", tipo);
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
        }
    }
}