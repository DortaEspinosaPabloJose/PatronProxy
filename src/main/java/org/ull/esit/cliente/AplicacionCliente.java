package es.ull.patronproxy.cliente;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Instancia cliente: sirve la interfaz web en localhost. */
public class AplicacionCliente {

    private static final int PUERTO_POR_DEFECTO = 8080;

    private record Recurso(String fichero, String tipo) {}

    /** Únicos ficheros estáticos que se sirven, indexados por ruta. */
    private static final Map<String, Recurso> ESTATICOS = Map.of(
            "/", new Recurso("/web/index.html", "text/html; charset=utf-8"),
            "/estilos.css", new Recurso("/web/estilos.css", "text/css; charset=utf-8"),
            "/app.js", new Recurso("/web/app.js", "text/javascript; charset=utf-8"));

    public static void main(String[] args) throws IOException {
        int puerto = leerPuerto(args);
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
        servidorWeb.start();
        System.out.println("Cliente disponible en http://localhost:" + puerto);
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
     * Punto de enganche para los contenidos del curso.
     * De momento devuelve una lista vacía; en módulos posteriores
     * los obtendrá de la instancia servidor a través del proxy.
     */
    private static void servirContenidos(HttpExchange intercambio) throws IOException {
        responder(intercambio, 200, "application/json; charset=utf-8",
                "[]".getBytes(StandardCharsets.UTF_8));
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
