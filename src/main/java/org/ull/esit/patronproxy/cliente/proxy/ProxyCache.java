package org.ull.esit.patronproxy.cliente.proxy;

import org.ull.esit.patronproxy.curso.Contexto;
import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.curso.Rol;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.modelo.Contenido;
import org.ull.esit.patronproxy.modelo.ResumenContenido;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Proxy de caché. Guarda listados, contenidos e imágenes, y descarta lo afectado
 * cuando se crea, edita o elimina un contenido.
 */
public class ProxyCache implements Curso {

    private final Curso siguiente;
    // El listado se guarda por rol: el servidor ya lo devuelve filtrado
    private final Map<Rol, List<ResumenContenido>> listados = new HashMap<>();
    private final Map<Integer, Contenido> contenidos = new HashMap<>();
    private final Map<Integer, byte[]> imagenes = new HashMap<>();
    // Cambia con cada invalidación, para no guardar respuestas que se quedaron antiguas por el camino
    private long version = 0;

    public ProxyCache(Curso siguiente) {
        this.siguiente = siguiente;
    }

    public synchronized void vaciar() {
        version++;
        listados.clear();
        contenidos.clear();
        imagenes.clear();
    }

    private synchronized void invalidar(int id) {
        version++;
        listados.clear();
        contenidos.remove(id);
        imagenes.remove(id);
    }

    private <K, V> V buscar(Map<K, V> mapa, K clave, String que, Contexto.Accion<V> cargar) throws IOException {
        long alEmpezar;
        synchronized (this) {
            V guardado = mapa.get(clave);
            if (guardado != null) {
                PuntoDeParada.nota("Acierto de caché: " + que + " se responde sin ir al servidor");
                return guardado;
            }
            alEmpezar = version;
        }
        V valor = cargar.ejecutar();
        synchronized (this) {
            if (version == alEmpezar) {
                mapa.put(clave, valor);
                PuntoDeParada.nota("Fallo de caché: " + que + " ha venido del servidor y queda guardado");
            }
        }
        return valor;
    }

    @Override
    public List<ResumenContenido> listar() throws IOException {
        return buscar(listados, Contexto.rol(), "el listado", siguiente::listar);
    }

    @Override
    public Contenido obtener(int id) throws IOException {
        return buscar(contenidos, id, "el contenido " + id, () -> siguiente.obtener(id));
    }

    @Override
    public byte[] obtenerImagen(int id) throws IOException {
        return buscar(imagenes, id, "la imagen " + id, () -> siguiente.obtenerImagen(id));
    }

    @Override
    public Contenido crear(String titulo, boolean isPhoto, boolean visible, String texto,
                           String nombreImagen, byte[] datosImagen) throws IOException {
        Contenido creado = siguiente.crear(titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
        invalidar(creado.getId());
        PuntoDeParada.nota("Se descarta el listado guardado, porque hay un contenido nuevo");
        return creado;
    }

    @Override
    public Contenido editar(int id, String titulo, boolean isPhoto, boolean visible, String texto,
                            String nombreImagen, byte[] datosImagen) throws IOException {
        try {
            return siguiente.editar(id, titulo, isPhoto, visible, texto, nombreImagen, datosImagen);
        } finally {
            invalidar(id);
            PuntoDeParada.nota("Se descarta lo guardado del contenido " + id);
        }
    }

    @Override
    public void eliminar(int id) throws IOException {
        try {
            siguiente.eliminar(id);
        } finally {
            invalidar(id);
            PuntoDeParada.nota("Se descarta lo guardado del contenido " + id);
        }
    }
}
