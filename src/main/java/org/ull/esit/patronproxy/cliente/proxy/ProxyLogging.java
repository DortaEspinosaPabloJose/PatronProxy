package org.ull.esit.patronproxy.cliente.proxy;

import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Contexto.Accion;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Proxy de registro: anota en la consola cada petición y cómo termina, incluidas las rechazadas. */
public class ProxyLogging implements Curso {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Curso siguiente;

    public ProxyLogging(Curso siguiente) {
        this.siguiente = siguiente;
    }

    private <T> T registrar(String operacion, Accion<T> accion) throws IOException {
        String resultado = "OK";
        try {
            return accion.ejecutar();
        } catch (IOException | RuntimeException e) {
            resultado = e.getClass().getSimpleName() + ": " + e.getMessage();
            throw e;
        } finally {
            String linea = LocalTime.now().format(HORA) + "  " + Contexto.rol() + "  "
                    + operacion + "  ->  " + resultado;
            System.out.println(linea);
            PuntoDeParada.nota("Registrado en consola: " + linea);
        }
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        return registrar("listar()", siguiente::listar);
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        return registrar("obtener(" + id + ")", () -> siguiente.obtener(id));
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        return registrar("obtenerImagen(" + id + ")", () -> siguiente.obtenerImagen(id));
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        return registrar("crear()", () -> siguiente.crear(titulo, isPhoto, visible, texto, nombreImagen, datosImagen));
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        return registrar("editar(" + id + ")",
                () -> siguiente.editar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen));
    }

    @Override
    public void eliminar(int id) throws IOException {
        registrar("eliminar(" + id + ")", () -> {
            siguiente.eliminar(id);
            return null;
        });
    }
}