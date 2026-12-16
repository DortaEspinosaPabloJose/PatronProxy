package org.ull.esit.patronproxy.demo;

import org.ull.esit.patronproxy.curso.Contexto;

import java.util.ArrayDeque;
import java.util.Deque;

/** Retiene las peticiones de demostración de esta instancia hasta que se pulse "Siguiente". */
public final class ControlDemo {

    private record Parada(long numero, String eslabon, String fase, String operacion,
                          String rol, String mensaje) {}

    private static final Deque<Parada> paradas = new ArrayDeque<>();
    private static long contador = 0;

    private ControlDemo() {}

    /** Bloquea el hilo actual hasta que se libere esta parada. */
    static synchronized void parar(String eslabon, String fase, String operacion,
                                   String rol, String mensaje) {
        if (!Contexto.demo()) {
            return;
        }
        Parada parada = new Parada(++contador, eslabon, fase, operacion, rol, mensaje);
        paradas.addLast(parada);
        try {
            while (paradas.contains(parada)) {
                ControlDemo.class.wait();
            }
        } catch (InterruptedException e) {
            paradas.remove(parada);
            Thread.currentThread().interrupt();
        }
    }

    public static synchronized void siguiente() {
        paradas.pollFirst();
        ControlDemo.class.notifyAll();
    }

    public static synchronized void soltarTodo() {
        Contexto.cancelarDemos();
        paradas.clear();
        ControlDemo.class.notifyAll();
    }

    public static synchronized boolean hayParada() {
        return !paradas.isEmpty();
    }

    /** JSON de la parada actual, o "null" si no hay ninguna. */
    public static synchronized String estado(String instancia) {
        Parada p = paradas.peekFirst();
        if (p == null) {
            return "null";
        }
        return "{\"clave\":" + cadena(instancia + "-" + p.numero)
                + ",\"instancia\":" + cadena(instancia)
                + ",\"eslabon\":" + cadena(p.eslabon)
                + ",\"fase\":" + cadena(p.fase)
                + ",\"operacion\":" + cadena(p.operacion)
                + ",\"rol\":" + cadena(p.rol)
                + ",\"mensaje\":" + cadena(p.mensaje) + "}";
    }

    private static String cadena(String valor) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}