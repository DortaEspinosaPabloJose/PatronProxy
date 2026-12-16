package org.ull.esit.patronproxy.cliente.proxy;

import org.ull.esit.patronproxy.curso.AccesoDenegadoException;
import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.json.LectorJsonContenido;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Proxy remoto: representa en la instancia cliente al {@code CursoReal} que vive en el servidor
 * y le delega cada operación por HTTP.
 */
public class ProxyRemoto implements Curso {

    private final String urlServidor;
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private final LectorJsonContenido lector = new LectorJsonContenido();

    public ProxyRemoto(int puertoServidor) {
        this.urlServidor = "http://localhost:" + puertoServidor;
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        return lector.leerResumenes(texto(enviar("GET", "/contenidos", BodyPublishers.noBody())));
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        return lector.leer(texto(enviar("GET", "/contenidos/" + id, BodyPublishers.noBody())));
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        return enviar("GET", "/imagenes/" + id, BodyPublishers.noBody());
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        return lector.leer(texto(enviar("POST",
                "/contenidos" + query(titulo, isPhoto, visible, nombreImagen),
                cuerpo(isPhoto, texto, datosImagen))));
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        return lector.leer(texto(enviar("PUT",
                "/contenidos/" + id + query(titulo, isPhoto, visible, nombreImagen),
                cuerpo(isPhoto, texto, datosImagen))));
    }

    @Override
    public void eliminar(int id) throws IOException {
        enviar("DELETE", "/contenidos/" + id, BodyPublishers.noBody());
    }

    private byte[] enviar(String metodo, String ruta, BodyPublisher cuerpo) throws IOException {
        PuntoDeParada.nota("Petición HTTP al servidor: " + metodo + " " + ruta.replaceAll("\\?.*", ""));
        HttpRequest.Builder constructor = HttpRequest.newBuilder(URI.create(urlServidor + ruta))
                .header("Content-Type", "application/octet-stream")
                .header("X-Rol", Contexto.rol().name())
                .method(metodo, cuerpo);
        if (Contexto.demo()) {
            // Sin tiempo límite: el servidor puede estar parado esperando a "Siguiente"
            constructor.header("X-Demo", "1");
        } else {
            constructor.timeout(Duration.ofSeconds(15));
        }
        HttpRequest peticion = constructor.build();
        HttpResponse<byte[]> respuesta;
        try {
            respuesta = http.send(peticion, BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Petición interrumpida", e);
        } catch (IOException e) {
            throw new IOException("No se puede conectar con el servidor en " + urlServidor, e);
        }
        int estado = respuesta.statusCode();
        if (estado >= 200 && estado < 300) {
            return respuesta.body();
        }
        String mensaje = texto(respuesta.body());
        switch (estado) {
            case 400 -> throw new IllegalArgumentException(mensaje);
            case 403 -> throw new AccesoDenegadoException(mensaje);
            case 404 -> throw new NoSuchElementException(mensaje);
            default -> throw new IOException(mensaje);
        }
    }

    private static BodyPublisher cuerpo(boolean isPhoto, String texto, byte[] datosImagen) {
        if (isPhoto) {
            return BodyPublishers.ofByteArray(datosImagen);
        }
        return BodyPublishers.ofString(texto == null ? "" : texto, StandardCharsets.UTF_8);
    }

    private static String query(String titulo, boolean isPhoto, boolean visible, String nombreImagen) {
        String query = "?isPhoto=" + isPhoto + "&visible=" + visible;
        if (titulo != null) query += "&titulo=" + codificar(titulo);
        if (nombreImagen != null) query += "&nombre=" + codificar(nombreImagen);
        return query;
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String texto(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}