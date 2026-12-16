package org.ull.esit.patronproxy.curso;

import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Sujeto del patrón proxy. La implementan {@code CursoReal} y todos los proxies de la cadena.
 * Todos los métodos lanzan {@link IllegalArgumentException} si los datos no son válidos,
 * {@link NoSuchElementException} si lo pedido no existe e {@link IOException} si falla el acceso.
 */
public interface Curso {

    /** Contenidos del curso, sin su body. */
    List<ResumenContenido> listar() throws IOException;

    /** Un contenido completo, con su body. */
    Contenido obtener(int id) throws IOException;

    /** Bytes de la imagen del contenido con ese id. */
    byte[] obtenerImagen(int id) throws IOException;

    /**
     * @param texto        texto del contenido, si no es imagen
     * @param nombreImagen nombre del fichero de imagen; null si no hay
     * @param datosImagen  bytes de la imagen
     */
    Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                    String nombreImagen, byte[] datosImagen) throws IOException;

    /** Igual que crear. Con nombreImagen null, una imagen conserva la que ya tenía. */
    Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                     String nombreImagen, byte[] datosImagen) throws IOException;

    void eliminar(int id) throws IOException;
}