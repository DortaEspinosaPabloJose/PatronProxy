package org.ull.esit.patronproxy.curso;

public enum Rol {
    ALUMNO, PROFESOR;

    /** Cualquier valor que no sea "profesor" se trata como alumno, el rol con menos permisos. */
    public static Rol desde(String valor) {
        return "profesor".equalsIgnoreCase(valor) ? PROFESOR : ALUMNO;
    }
}