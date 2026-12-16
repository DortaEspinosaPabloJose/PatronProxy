package org.ull.esit.patronproxy.cliente.proxy;

import org.ull.esit.patronproxy.curso.Curso;
import org.ull.esit.patronproxy.demo.PuntoDeParada;
import org.ull.esit.patronproxy.modelo.Contenido;

import java.io.IOException;

/**
 * Proxy virtual de un contenido. Se crea sin body y solo lo pide
 * al siguiente eslabón la primera vez que alguien lo necesita.
 */
public class ProxyContenido {

    private final int id;
    private final Curso origen;
    private Contenido real;

    public ProxyContenido(int id, Curso origen) {
        this.id = id;
        this.origen = origen;
    }

    public synchronized Contenido obtener() throws IOException {
        if (real == null) {
            PuntoDeParada.nota("Lazy loading: el body de " + id + " no estaba cargado, se ha pedido ahora");
            real = origen.obtener(id);
        } else {
            PuntoDeParada.nota("Lazy loading: el body de " + id + " ya estaba cargado, se responde sin seguir la cadena");
        }
        return real;
    }
}