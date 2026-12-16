package org.ull.esit.patronproxy.proxy;

import org.ull.esit.patronproxy.curso.AccesoDenegadoException;
import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.curso.Rol;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.util.List;

/**
 * Proxy de protección. Se usa en las dos instancias: en el cliente corta pronto
 * y en el servidor protege a CursoReal de peticiones que no pasen por el cliente.
 */
public class ProxySeguridad implements Curso {

    private final Curso siguiente;

    public ProxySeguridad(Curso siguiente) {
        this.siguiente = siguiente;
    }

    public boolean tienePermisos() {
        return Contexto.rol() == Rol.PROFESOR;
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        List<ResumenContenido> todos = siguiente.listar();
        if (tienePermisos()) {
            PuntoDeParada.nota("Es profesor: ve todos los contenidos");
            return todos;
        }
        List<ResumenContenido> visibles = todos.stream().filter(ResumenContenido::visible).toList();
        PuntoDeParada.nota("Es alumno: se le entregan solo los contenidos visibles (" + visibles.size() + ")");
        return visibles;
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        exigirVisible(id);
        return siguiente.obtener(id);
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        exigirVisible(id);
        return siguiente.obtenerImagen(id);
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        exigirProfesor("crear contenidos");
        return siguiente.crear(titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        exigirProfesor("editar contenidos");
        return siguiente.editar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
    }

    @Override
    public void eliminar(int id) throws IOException {
        exigirProfesor("eliminar contenidos");
        siguiente.eliminar(id);
    }

    private void exigirProfesor(String accion) {
        if (!tienePermisos()) {
            denegar("Un alumno no puede " + accion);
        }
        PuntoDeParada.nota("Permiso concedido: es profesor");
    }

    private void exigirVisible(int id) throws IOException {
        if (tienePermisos()) {
            PuntoDeParada.nota("Permiso concedido: es profesor");
            return;
        }
        boolean visible = Contexto.sinDemo(siguiente::listar).stream()
                .anyMatch(r -> r.id() == id && r.visible());
        if (!visible) {
            denegar("El contenido " + id + " no está disponible para el alumnado");
        }
        PuntoDeParada.nota("Permiso concedido: el contenido es visible para el alumnado");
    }

    private void denegar(String motivo) {
        PuntoDeParada.nota("RECHAZADA. La petición no pasa al siguiente eslabón");
        throw new AccesoDenegadoException(motivo);
    }
}