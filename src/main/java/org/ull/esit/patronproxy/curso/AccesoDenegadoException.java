package org.ull.esit.patronproxy.curso;

/** La lanza ProxySeguridad cuando el rol no permite la operación. */
public class AccesoDenegadoException extends RuntimeException {
    public AccesoDenegadoException(String mensaje) {
        super(mensaje);
    }
}