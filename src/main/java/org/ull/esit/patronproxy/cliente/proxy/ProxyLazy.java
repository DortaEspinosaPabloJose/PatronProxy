package org.ull.esit.patronproxy.cliente.proxy;

import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Eslabón de lazy loading: mantiene un {@link ProxyContenido} por cada contenido del curso. */
public class ProxyLazy implements Curso {

    private final Curso siguiente;
    private final Map<Integer, ProxyContenido> proxies = new ConcurrentHashMap<>();

    public ProxyLazy(Curso siguiente) {
        this.siguiente = siguiente;
    }

    /** Vuelve a dejar todos los contenidos sin cargar. */
    public void reiniciar() {
        proxies.clear();
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        return siguiente.listar();
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        return proxies.computeIfAbsent(id, i -> new ProxyContenido(i, siguiente)).obtener();
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        return siguiente.obtenerImagen(id);
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        Contenido creado = siguiente.crear(titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
        proxies.remove(creado.getId());
        return creado;
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        try {
            return siguiente.editar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
        } finally {
            proxies.remove(id);
        }
    }

    @Override
    public void eliminar(int id) throws IOException {
        try {
            siguiente.eliminar(id);
        } finally {
            proxies.remove(id);
        }
    }
}