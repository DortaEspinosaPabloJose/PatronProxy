package org.ull.esit.patronproxy.servidor;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.patronproxy.curso.AccesoDenegadoException;
import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.curso.Rol;
import org.ull.esit.patronproxy.demo.ControlDemo;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.proxy.ProxySeguridad;
import org.ull.esit.patronproxy.json.CreadorJsonContenido;
import org.ull.esit.patronproxy.modelo.Contenido;

import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/** Instancia servidor: guarda los contenidos del curso y los sirve por HTTP en localhost. */
public class AplicacionServidor {

    private static final int PUERTO_POR_DEFECTO = 9000;

    private static final CreadorJsonContenido creadorJson = new CreadorJsonContenido();
    private static Curso curso;

    public static void main(String[] args) throws IOException {
        int puerto = leerPuerto(args);
        curso = new PuntoDeParada("ProxySeguridadServidor", new ProxySeguridad(
                new PuntoDeParada("CursoReal", new CursoReal(Path.of("datos-servidor")))));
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
        // Varios hilos: una petición en pausa no debe bloquear al botón "Siguiente"
        servidorWeb.setExecutor(Executors.newCachedThreadPool());
        servidorWeb.createContext("/demo/", AplicacionServidor::servirDemo);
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
        iniciarContexto(intercambio);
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
        } catch (AccesoDenegadoException e) {
            responderTexto(intercambio, 403, e.getMessage());
        } catch (IllegalArgumentException e) {
            responderTexto(intercambio, 400, e.getMessage());
        } catch (NoSuchElementException e) {
            responderTexto(intercambio, 404, e.getMessage());
        } catch (IOException e) {
            e.printStackTrace();
            responderTexto(intercambio, 500, "Error al acceder a los ficheros");
        } finally {
            Contexto.limpiar();
        }
    }

    private static void iniciarContexto(HttpExchange intercambio) {
        Headers cabeceras = intercambio.getRequestHeaders();
        Contexto.iniciar(Rol.desde(cabeceras.getFirst("X-Rol")), "1".equals(cabeceras.getFirst("X-Demo")));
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
        boolean visible = !"false".equals(query.get("visible"));
        String nombre = isPhoto ? query.get("nombre") : null;
        return id == null
                ? curso.crear(titulo, isPhoto, visible, texto, nombre, cuerpo)
                : curso.editar(id, titulo, isPhoto, visible, texto, nombre, cuerpo);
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

    /** GET /imagenes/{id}: la imagen del contenido con ese id. */
    private static void servirImagen(HttpExchange intercambio) throws IOException {
        String ruta = intercambio.getRequestURI().getPath();
        if (!intercambio.getRequestMethod().equals("GET") || !ruta.matches("/imagenes/\\d+")) {
            responderTexto(intercambio, 404, "No encontrado");
            return;
        }
        iniciarContexto(intercambio);
        try {
            byte[] datos = curso.obtenerImagen(idDe(ruta));
            responder(intercambio, 200, tipoDeImagen(datos), datos);
        } catch (AccesoDenegadoException e) {
            responderTexto(intercambio, 403, e.getMessage());
        } catch (NoSuchElementException | IllegalArgumentException e) {
            responderTexto(intercambio, 404, e.getMessage());
        } catch (IOException e) {
            e.printStackTrace();
            responderTexto(intercambio, 500, "Error al obtener la imagen");
        } finally {
            Contexto.limpiar();
        }
    }

    private static String tipoDeImagen(byte[] d) {
        if (d.length > 3 && (d[0] & 0xff) == 0x89 && d[1] == 'P') return "image/png";
        if (d.length > 2 && (d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xd8) return "image/jpeg";
        if (d.length > 3 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F') return "image/gif";
        if (d.length > 11 && d[0] == 'R' && d[8] == 'W' && d[9] == 'E') return "image/webp";
        return "application/octet-stream";
    }

    /** Control del modo demostración. Lo usa la instancia cliente. */
    private static void servirDemo(HttpExchange intercambio) throws IOException {
        String accion = intercambio.getRequestMethod() + " " + intercambio.getRequestURI().getPath();
        switch (accion) {
            case "GET /demo/estado" -> { }
            case "POST /demo/siguiente" -> ControlDemo.siguiente();
            case "POST /demo/soltar" -> ControlDemo.soltarTodo();
            default -> {
                responderTexto(intercambio, 404, "No encontrado");
                return;
            }
        }
        responderJson(intercambio, 200, ControlDemo.estado("servidor"));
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
            // Sin caché del navegador, para que todas las peticiones pasen por los proxies
            intercambio.getResponseHeaders().set("Cache-Control", "no-store");
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
        }
    }
}