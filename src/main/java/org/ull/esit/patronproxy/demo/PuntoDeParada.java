package org.ull.esit.patronproxy.demo;

import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Contexto.Accion;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Envuelve un eslabón de la cadena para que las peticiones de demostración se detengan
 * al entrar en él (ida) y al salir (vuelta). Así ni los proxies ni CursoReal saben de pausas.
 * Los proxies solo explican lo que hacen con {@link #nota(String)}.
 */
public class PuntoDeParada implements Curso {

    private static final ThreadLocal<Deque<List<String>>> notas = ThreadLocal.withInitial(ArrayDeque::new);

    private final String nombre;
    private final Curso eslabon;

    public PuntoDeParada(String nombre, Curso eslabon) {
        this.nombre = nombre;
        this.eslabon = eslabon;
    }

    /** Añade una explicación a la parada de vuelta del eslabón que se está ejecutando. */
    public static void nota(String texto) {
        List<String> actuales = notas.get().peek();
        if (actuales != null) actuales.add(texto);
    }

    private <T> T pasar(String operacion, Accion<T> accion) throws IOException {
        if (!Contexto.demo()) {
            return accion.ejecutar();
        }
        String rol = Contexto.rol().name().toLowerCase();
        ControlDemo.parar(nombre, "ida", operacion, rol, "La petición llega a " + nombre);
        List<String> propias = new ArrayList<>();
        notas.get().push(propias);
        String resultado = "Devuelve la respuesta";
        try {
            return accion.ejecutar();
        } catch (IOException | RuntimeException e) {
            resultado = "Devuelve un error: " + e.getMessage();
            throw e;
        } finally {
            notas.get().pop();
            propias.add(resultado);
            ControlDemo.parar(nombre, "vuelta", operacion, rol, String.join(". ", propias));
        }
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        return pasar("listar()", eslabon::listar);
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        return pasar("obtener(" + id + ")", () -> eslabon.obtener(id));
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        return pasar("obtenerImagen(" + id + ")", () -> eslabon.obtenerImagen(id));
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        return pasar("crear()", () -> eslabon.crear(titulo, isPhoto, visible, texto, nombreImagen, datosImagen));
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        return pasar("editar(" + id + ")",
                () -> eslabon.editar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen));
    }

    @Override
    public void eliminar(int id) throws IOException {
        pasar("eliminar(" + id + ")", () -> {
            eslabon.eliminar(id);
            return null;
        });
    }
}