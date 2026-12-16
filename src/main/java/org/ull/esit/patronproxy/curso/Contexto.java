package org.ull.esit.patronproxy.curso;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Datos de la petición HTTP que se está atendiendo en el hilo actual:
 * quién la hace y si hay que mostrarla en el modo demostración.
 */
public final class Contexto {


    @FunctionalInterface
    public interface Accion<T> {
        T ejecutar() throws java.io.IOException;
    }

    private static final ThreadLocal<Rol> rol = ThreadLocal.withInitial(() -> Rol.ALUMNO);
    private static final ThreadLocal<Boolean> demo = ThreadLocal.withInitial(() -> false);
    // Aumenta al cancelar la demo: las peticiones empezadas antes dejan de ser de demostración
    private static final AtomicLong epoca = new AtomicLong();
    private static final ThreadLocal<Long> epocaPeticion = ThreadLocal.withInitial(epoca::get);

    private Contexto() {}

    public static void iniciar(Rol rolPeticion, boolean demoPeticion) {
        rol.set(rolPeticion);
        demo.set(demoPeticion);
        epocaPeticion.set(epoca.get());
    }

    public static void limpiar() {
        rol.remove();
        demo.remove();
        epocaPeticion.remove();
    }

    /** Las peticiones de demostración en curso continúan hasta el final sin más pausas. */
    public static void cancelarDemos() {
        epoca.incrementAndGet();
    }

    public static Rol rol() {
        return rol.get();
    }

    public static boolean demo() {
        return demo.get() && epocaPeticion.get() == epoca.get();
    }

    /** Ejecuta una llamada auxiliar sin pausas de demostración. */
    public static <T> T sinDemo(Accion<T> accion) throws java.io.IOException {
        boolean anterior = demo.get();
        demo.set(false);
        try {
            return accion.ejecutar();
        } finally {
            demo.set(anterior);
        }
    }
}