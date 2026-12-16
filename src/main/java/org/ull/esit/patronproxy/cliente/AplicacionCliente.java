package org.ull.esit.patronproxy.cliente;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.patronproxy.cliente.proxy.ProxyCurso;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.json.CreadorJsonContenido;
import org.ull.esit.patronproxy.modelo.Contenido;

import java.io.IOException;
import java.io.InputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/** Instancia cliente: sirve la interfaz web en localhost. */
public class AplicacionCliente {

    private static final int PUERTO_POR_DEFECTO = 8080;
    private static final int PUERTO_SERVIDOR_POR_DEFECTO = 9000;

    private static final CreadorJsonContenido creadorJson = new CreadorJsonContenido();
    private static Curso curso;

    private record Recurso(String fichero, String tipo) {}

    /** Únicos ficheros estáticos que se sirven, indexados por ruta. */
    private static final Map<String, Recurso> ESTATICOS = Map.of(
            "/", new Recurso("/web/index.html", "text/html; charset=utf-8"),
            "/estilos.css", new Recurso("/web/estilos.css", "text/css; charset=utf-8"),
            "/app.js", new Recurso("/web/app.js", "text/javascript; charset=utf-8"));

    public static void main(String[] args) throws IOException {
        int puerto = leerPuerto(args, 0, PUERTO_POR_DEFECTO);
        int puertoServidor = leerPuerto(args, 1, PUERTO_SERVIDOR_POR_DEFECTO);
        curso = new ProxyCurso(puertoServidor);
        HttpServer servidorWeb;
        try {
            servidorWeb = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), puerto), 0);
        } catch (BindException e) {
            System.err.println("El puerto " + puerto + " está ocupado. Prueba con otro:");
            System.err.println("  java -jar target/patron-proxy.jar 9090");
            System.exit(1);
            return;
        }
        servidorWeb.createContext("/", AplicacionCliente::servirEstatico);
        servidorWeb.createContext("/contenidos", AplicacionCliente::servirContenidos);
        servidorWeb.createContext("/imagenes/", AplicacionCliente::servirImagen);
        servidorWeb.start();
        System.out.println("Cliente disponible en http://localhost:" + puerto);
    }

    private static int leerPuerto(String[] args, int posicion, int porDefecto) {
        if (args.length <= posicion) {
            return porDefecto;
        }
        try {
            int puerto = Integer.parseInt(args[posicion]);
            if (puerto >= 1 && puerto <= 65535) {
                return puerto;
            }
        } catch (NumberFormatException e) {
            // Se informa abajo
        }
        System.err.println("Puerto no válido: " + args[posicion] + " (debe estar entre 1 y 65535)");
        System.exit(1);
        return -1;
    }

    private static void servirEstatico(HttpExchange intercambio) throws IOException {
        Recurso recurso = ESTATICOS.get(intercambio.getRequestURI().getPath());
        if (recurso == null) {
            responder(intercambio, 404, "text/plain; charset=utf-8",
                    "No encontrado".getBytes(StandardCharsets.UTF_8));
            return;
        }
        try (InputStream entrada = AplicacionCliente.class.getResourceAsStream(recurso.fichero())) {
            responder(intercambio, 200, recurso.tipo(), entrada.readAllBytes());
        }
    }

    /**
     * Rutas que usa la página. Todas se atienden a través de {@link ProxyCurso}.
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
            responderTexto(intercambio, 500, e.getMessage());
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

    /** GET /imagenes/{nombre}: provisional, hasta que las sirva la instancia servidor. */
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