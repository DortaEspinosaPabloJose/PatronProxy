// Panel del modo demostración: muestra dónde está detenida la petición y permite avanzarla.
const CLAVE_DEMO = "demo";

const interruptorDemo = document.getElementById("demo-activa");
const panelDemo = document.getElementById("panel-demo");
const botonSiguiente = document.getElementById("demo-siguiente");
const operacionDemo = document.getElementById("demo-operacion");
const mensajeDemo = document.getElementById("demo-mensaje");
const historialDemo = document.getElementById("demo-historial");
const resultadoDemo = document.getElementById("demo-resultado");

let claveParada = null;

function control(accion) {
  return fetch("/demo/" + accion, { method: "POST", headers: { "X-Demo-Control": "1" } });
}

function aplicarDemo(activa) {
  interruptorDemo.checked = activa;
  panelDemo.hidden = !activa;
  document.body.classList.toggle("con-demo", activa);
  try { localStorage.setItem(CLAVE_DEMO, activa ? "1" : "0"); } catch (e) {}
}

function pintarParada(parada) {
  document.querySelectorAll(".cadena .activo")
    .forEach((li) => li.classList.remove("activo", "ida", "vuelta"));
  botonSiguiente.disabled = !parada;
  if (!parada) {
    if (claveParada !== null) {
      operacionDemo.textContent = "Sin peticiones en pausa";
      mensajeDemo.textContent = "Recarga la página, haz scroll o lanza un escenario.";
    }
    claveParada = null;
    return;
  }
  const caja = document.querySelector(`[data-eslabon="${parada.eslabon}"]`);
  if (caja) caja.classList.add("activo", parada.fase);
  if (parada.clave === claveParada) return;
  claveParada = parada.clave;
  operacionDemo.textContent = `${parada.operacion} · ${parada.rol} · ${parada.fase}`;
  mensajeDemo.textContent = parada.mensaje;
  const linea = document.createElement("li");
  const nombre = parada.eslabon === "ProxySeguridadServidor" ? "ProxySeguridad (servidor)" : parada.eslabon;
  linea.textContent = `${parada.fase === "ida" ? "↓" : "↑"} ${nombre}: ${parada.mensaje}`;
  historialDemo.prepend(linea);
  historialDemo.reversed = true;
}

async function sondear() {
  if (interruptorDemo.checked) {
    try {
      const respuesta = await fetch("/demo/estado");
      const parada = await respuesta.json();
      if (interruptorDemo.checked) pintarParada(parada);
    } catch (e) {
      // El cliente no responde: se reintenta en la siguiente vuelta
    }
  }
  setTimeout(sondear, 300);
}

interruptorDemo.addEventListener("change", () => {
  aplicarDemo(interruptorDemo.checked);
  // Al salir de la demo, lo que estuviera en pausa termina solo
  if (!interruptorDemo.checked) control("soltar");
});

botonSiguiente.addEventListener("click", async () => {
  botonSiguiente.disabled = true;
  await control("siguiente");
});

document.getElementById("demo-vaciar").addEventListener("click", async () => {
  const respuesta = await control("vaciar");
  resultadoDemo.textContent = respuesta.ok
    ? "Caché vaciada y contenidos sin cargar. Recarga la página para repetir."
    : "No se ha podido vaciar la caché.";
});

async function lanzarEscenario(tipo) {
  resultadoDemo.textContent = "Petición en marcha…";
  try {
    // El listado de profesor, sin pausas, sirve para elegir sobre qué contenido probar
    const listado = await fetch("/contenidos", { headers: { "X-Rol": "profesor" } });
    if (!listado.ok) throw new Error(await listado.text());
    const todos = await listado.json();
    const objetivo = todos.find((c) => (tipo === "oculto" ? !c.visible : true));
    if (!objetivo) {
      resultadoDemo.textContent = tipo === "oculto"
        ? "No hay ningún contenido oculto. Oculta uno como profesor y vuelve a probar."
        : "No hay contenidos. Crea uno como profesor y vuelve a probar.";
      return;
    }
    const url = "/contenidos/" + objetivo.id;
    let opciones = {};
    if (tipo === "eliminar") opciones = { method: "DELETE" };
    if (tipo === "editar") opciones = {
      method: "PUT",
      headers: { "Content-Type": "application/octet-stream" },
      body: "Texto cambiado por un alumno",
    };
    const ruta = tipo === "editar"
      ? url + "?" + new URLSearchParams({ titulo: objetivo.titulo, isPhoto: false, visible: objetivo.visible })
      : url;
    const respuesta = await api(ruta, opciones, "alumno");
    resultadoDemo.textContent = respuesta.status === 403
      ? "Rechazada (403): " + await respuesta.text()
      : "Respuesta " + respuesta.status;
  } catch (e) {
    resultadoDemo.textContent = "No se ha podido lanzar: " + e.message;
  }
}

document.querySelectorAll("[data-escenario]").forEach((boton) =>
  boton.addEventListener("click", () => lanzarEscenario(boton.dataset.escenario))
);

let demoGuardada = false;
try { demoGuardada = localStorage.getItem(CLAVE_DEMO) === "1"; } catch (e) {}
aplicarDemo(demoGuardada);
sondear();