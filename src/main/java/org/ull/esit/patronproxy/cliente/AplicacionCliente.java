package org.ull.esit.patronproxy.cliente;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.patronproxy.cliente.proxy.ProxyCache;
import org.ull.esit.patronproxy.cliente.proxy.ProxyLazy;
import org.ull.esit.patronproxy.cliente.proxy.ProxyLogging;
import org.ull.esit.patronproxy.cliente.proxy.ProxyRemoto;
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
import java.io.InputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/** Instancia cliente: sirve la interfaz web en localhost. */
public class AplicacionCliente {

    private static final int PUERTO_POR_DEFECTO = 8080;
    private static final int PUERTO_SERVIDOR_POR_DEFECTO = 9000;

    private static final CreadorJsonContenido creadorJson = new CreadorJsonContenido();
    private static Curso curso;
    private static ProxyLazy proxyLazy;
    private static ProxyCache proxyCache;
    private static String urlServidor;
    private static final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private record Recurso(String fichero, String tipo) {}

    /** Únicos ficheros estáticos que se sirven, indexados por ruta. */
    private static final Map<String, Recurso> ESTATICOS = Map.of(
            "/", new Recurso("/web/index.html", "text/html; charset=utf-8"),
            "/estilos.css", new Recurso("/web/estilos.css", "text/css; charset=utf-8"),
            "/app.js", new Recurso("/web/app.js", "text/javascript; charset=utf-8"),
            "/demo.js", new Recurso("/web/demo.js", "text/javascript; charset=utf-8"));

    public static void main(String[] args) throws IOException {
        int puerto = leerPuerto(args, 0, PUERTO_POR_DEFECTO);
        int puertoServidor = leerPuerto(args, 1, PUERTO_SERVIDOR_POR_DEFECTO);
        urlServidor = "http://localhost:" + puertoServidor;
        curso = montarCadena(puertoServidor);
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
        // Varios hilos: una petición en pausa no debe bloquear al botón "Siguiente"
        servidorWeb.setExecutor(Executors.newCachedThreadPool());
        servidorWeb.createContext("/demo/", AplicacionCliente::servirDemo);
        servidorWeb.start();
        System.out.println("Cliente disponible en http://localhost:" + puerto);
    }

    /** Logging -> Seguridad -> ProxyContenido (lazy) -> Caché -> Remoto. Se monta de dentro afuera. */
    private static Curso montarCadena(int puertoServidor) {
        Curso remoto = new PuntoDeParada("ProxyRemoto", new ProxyRemoto(puertoServidor));
        proxyCache = new ProxyCache(remoto);
        Curso cache = new PuntoDeParada("ProxyCache", proxyCache);
        proxyLazy = new ProxyLazy(cache);
        Curso lazy = new PuntoDeParada("ProxyContenido", proxyLazy);
        Curso seguridad = new PuntoDeParada("ProxySeguridad", new ProxySeguridad(lazy));
        return new PuntoDeParada("ProxyLogging", new ProxyLogging(seguridad));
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
     * Rutas que usa la página. Todas se atienden a través de la cadena de proxies.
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
            responderTexto(intercambio, 500, e.getMessage());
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

    /** Control del modo demostración. Junta las paradas del cliente y las del servidor. */
    private static void servirDemo(HttpExchange intercambio) throws IOException {
        String ruta = intercambio.getRequestURI().getPath();
        boolean post = intercambio.getRequestMethod().equals("POST");
        if (post && !"1".equals(intercambio.getRequestHeaders().getFirst("X-Demo-Control"))) {
            responderTexto(intercambio, 400, "Petición no admitida");
            return;
        }
        switch (ruta) {
            case "/demo/estado" -> {
                String estado = ControlDemo.hayParada() ? ControlDemo.estado("cliente") : alServidor("GET", "estado");
                responderJson(intercambio, 200, estado);
            }
            case "/demo/siguiente" -> {
                if (!post) { responderTexto(intercambio, 405, "Usa POST"); return; }
                if (ControlDemo.hayParada()) ControlDemo.siguiente(); else alServidor("POST", "siguiente");
                responderJson(intercambio, 200, "null");
            }
            case "/demo/soltar" -> {
                if (!post) { responderTexto(intercambio, 405, "Usa POST"); return; }
                ControlDemo.soltarTodo();
                alServidor("POST", "soltar");
                responderJson(intercambio, 200, "null");
            }
            case "/demo/vaciar" -> {
                if (!post) { responderTexto(intercambio, 405, "Usa POST"); return; }
                proxyLazy.reiniciar();
                proxyCache.vaciar();
                responderJson(intercambio, 200, "null");
            }
            default -> responderTexto(intercambio, 404, "No encontrado");
        }
    }

    private static String alServidor(String metodo, String accion) {
        HttpRequest peticion = HttpRequest.newBuilder(URI.create(urlServidor + "/demo/" + accion))
                .timeout(Duration.ofSeconds(3))
                .method(metodo, HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            return http.send(peticion, HttpResponse.BodyHandlers.ofString()).body();
        } catch (IOException e) {
            return "null";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "null";
        }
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