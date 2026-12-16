const CLAVE_ROL = "rol";

const estado = document.getElementById("estado");
const mensajeEstado = document.getElementById("mensaje-estado");
const botonAnadir = document.getElementById("boton-anadir");
const lista = document.getElementById("lista-contenidos");

let cargaCorrecta = false;

function rolActual() {
  return document.querySelector('input[name="rol"]:checked').value;
}

function restaurarRol() {
  try {
    const guardado = localStorage.getItem(CLAVE_ROL);
    if (guardado === "alumno" || guardado === "profesor") {
      document.querySelector(`input[name="rol"][value="${guardado}"]`).checked = true;
    }
  } catch (e) {
    // Sin almacenamiento disponible: se queda en Alumno
  }
}

function actualizarBoton() {
  botonAnadir.hidden = !cargaCorrecta || rolActual() !== "profesor";
}

// Construye el elemento de un contenido.
// Formato: { id: int, titulo: String, isPhoto: bool, body: String }.
// Si isPhoto es true, body es el nombre de la imagen; si no, el texto completo.
function crearElementoContenido(contenido) {
  const articulo = document.createElement("article");
  articulo.className = "contenido";

  if (contenido.titulo) {
    const titulo = document.createElement("h2");
    titulo.textContent = contenido.titulo;
    articulo.appendChild(titulo);
  }

  if (contenido.isPhoto) {
    const imagen = document.createElement("img");
    imagen.src = "/imagenes/" + encodeURIComponent(contenido.body);
    imagen.alt = contenido.titulo || "";
    articulo.appendChild(imagen);
  } else {
    const texto = document.createElement("p");
    texto.textContent = contenido.body || "";
    articulo.appendChild(texto);
  }
  return articulo;
}

function mostrarContenidos(contenidos) {
  lista.replaceChildren(...contenidos.map(crearElementoContenido));
  mensajeEstado.textContent = "Todavía no hay contenidos en este curso";
  estado.hidden = contenidos.length > 0;
}

async function cargarContenidos() {
  try {
    const respuesta = await fetch("/contenidos");
    if (!respuesta.ok) throw new Error(`HTTP ${respuesta.status}`);
    mostrarContenidos(await respuesta.json());
    cargaCorrecta = true;
  } catch (e) {
    console.error(e);
    mensajeEstado.textContent = "No se han podido cargar los contenidos";
  }
  actualizarBoton();
}

document.querySelectorAll('input[name="rol"]').forEach((opcion) =>
  opcion.addEventListener("change", () => {
    try { localStorage.setItem(CLAVE_ROL, rolActual()); } catch (e) {}
    actualizarBoton();
  })
);

restaurarRol();
cargarContenidos();
