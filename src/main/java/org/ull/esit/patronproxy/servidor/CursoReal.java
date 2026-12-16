package org.ull.esit.patronproxy.servidor;

import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.json.CreadorJsonContenido;
import org.ull.esit.patronproxy.json.LectorJsonContenido;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.Imagen;
import org.ull.esit.patronproxy.modelo.ResumenContenido;
import org.ull.esit.patronproxy.modelo.Texto;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Stream;

/** Sujeto real del patrón proxy. Guarda un .json por contenido en contenidos/ y las imágenes en imagenes/. */
public class CursoReal implements Curso {

    private static final Set<String> EXTENSIONES = Set.of("png", "jpg", "jpeg", "gif", "webp");

    private final Path carpetaContenidos;
    private final Path carpetaImagenes;
    private final LectorJsonContenido lector = new LectorJsonContenido();
    private final CreadorJsonContenido creador = new CreadorJsonContenido();

    public CursoReal(Path base) throws IOException {
        carpetaContenidos = Files.createDirectories(base.resolve("contenidos"));
        carpetaImagenes = Files.createDirectories(base.resolve("imagenes"));
    }

    @Override
    public synchronized List<ResumenContenido> listar() throws IOException {
        return leerTodos().stream()
                .map(c -> new ResumenContenido(c.getId(), c.getTitulo(), c.isPhoto(), c.isVisible()))
                .toList();
    }

    @Override
    public synchronized byte[] obtenerImagen(int id) throws IOException {
        Contenido contenido = obtener(id);
        Path imagen = contenido.isPhoto() ? rutaImagen(contenido.getBody()) : null;
        if (imagen == null || !Files.isRegularFile(imagen)) {
            throw new NoSuchElementException("El contenido " + id + " no tiene imagen");
        }
        return Files.readAllBytes(imagen);
    }

    @Override
    public synchronized Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                                        String nombreImagen, byte[] datosImagen) throws IOException {
        return guardar(null, titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
    }

    @Override
    public synchronized Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                                         String nombreImagen, byte[] datosImagen) throws IOException {
        return guardar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
    }

    /** Contenidos completos, ordenados por id. */
    private List<Contenido> leerTodos() throws IOException {
        List<Contenido> contenidos = new ArrayList<>();
        List<Path> ficheros;
        try (Stream<Path> s = Files.list(carpetaContenidos)) {
            ficheros = s.filter(f -> f.getFileName().toString().endsWith(".json")).toList();
        }
        for (Path fichero : ficheros) {
            try {
                contenidos.add(lector.leer(Files.readString(fichero)));
            } catch (IllegalArgumentException | IOException e) {
                System.err.println("Se ignora " + fichero + ": " + e);
            }
        }
        contenidos.sort(Comparator.comparingInt(Contenido::getId));
        return contenidos;
    }

    /**
     * Crea (id == null) o edita (id != null) un contenido.
     *
     * @param texto         texto del contenido, si no es imagen
     * @param nombreImagen  nombre del fichero subido; null si no se ha elegido ninguno
     * @param datosImagen   bytes del fichero subido
     */
    private Contenido guardar(Integer id, String titulo, boolean isPhoto, boolean visible,
                              String texto, String nombreImagen, byte[] datosImagen) throws IOException {
        if (titulo == null || titulo.isBlank()) {
            throw new IllegalArgumentException("El título es obligatorio");
        }
        Contenido anterior = id == null ? null : obtener(id);
        int idFinal = id == null ? siguienteId() : id;

        Contenido nuevo;
        if (!isPhoto) {
            if (texto == null || texto.isBlank()) {
                throw new IllegalArgumentException("El texto es obligatorio");
            }
            nuevo = new Texto(idFinal, titulo, texto, visible);
        } else if (nombreImagen != null) {
            nuevo = new Imagen(idFinal, titulo, guardarImagen(nombreImagen, datosImagen), visible);
        } else if (anterior != null && anterior.isPhoto()) {
            nuevo = new Imagen(idFinal, titulo, anterior.getBody(), visible);
        } else {
            throw new IllegalArgumentException("Tienes que elegir una imagen");
        }

        Files.writeString(ficheroDe(idFinal), creador.crear(nuevo), StandardCharsets.UTF_8);
        if (anterior != null && anterior.isPhoto()) {
            borrarImagenSiNadieLaUsa(anterior.getBody());
        }
        return nuevo;
    }

    /** Borra el .json y, si era una imagen que no usa ningún otro contenido, también la imagen. */
    @Override
    public synchronized void eliminar(int id) throws IOException {
        Contenido contenido = obtener(id);
        Files.delete(ficheroDe(id));
        if (contenido.isPhoto()) {
            borrarImagenSiNadieLaUsa(contenido.getBody());
        }
    }

    private void borrarImagenSiNadieLaUsa(String nombre) throws IOException {
        boolean enUso = leerTodos().stream().anyMatch(c -> c.isPhoto() && c.getBody().equals(nombre));
        Path imagen = rutaImagen(nombre);
        if (!enUso && imagen != null) {
            Files.deleteIfExists(imagen);
        }
    }

    /** Ruta de una imagen dentro de imagenes/, o null si el nombre no es válido. */
    private Path rutaImagen(String nombre) {
        if (nombre.isBlank() || nombre.contains("/") || nombre.contains("\\")
                || !EXTENSIONES.contains(extension(nombre))) {
            return null;
        }
        return carpetaImagenes.resolve(nombre);
    }

    private String guardarImagen(String nombre, byte[] datos) throws IOException {
        if (rutaImagen(nombre) == null) {
            throw new IllegalArgumentException("Formato no admitido (usa png, jpg, jpeg, gif o webp)");
        }
        if (datos.length == 0) {
            throw new IllegalArgumentException("El fichero de imagen está vacío");
        }
        int punto = nombre.lastIndexOf('.');
        String candidato = nombre;
        for (int n = 1; ; n++) {
            try {
                Files.createFile(rutaImagen(candidato));
                break;
            } catch (FileAlreadyExistsException e) {
                candidato = nombre.substring(0, punto) + "-" + n + nombre.substring(punto);
            }
        }
        Files.write(rutaImagen(candidato), datos);
        return candidato;
    }

    @Override
    public synchronized Contenido obtener(int id) throws IOException {
        Path fichero = ficheroDe(id);
        if (!Files.exists(fichero)) {
            throw new NoSuchElementException("No existe el contenido " + id);
        }
        return lector.leer(Files.readString(fichero));
    }

    /** Mayor id existente + 1. */
    private int siguienteId() throws IOException {
        int id = leerTodos().stream().mapToInt(Contenido::getId).max().orElse(0) + 1;
        while (Files.exists(ficheroDe(id))) {
            id++;
        }
        return id;
    }

    private Path ficheroDe(int id) {
        return carpetaContenidos.resolve(id + ".json");
    }

    private static String extension(String nombre) {
        return nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}