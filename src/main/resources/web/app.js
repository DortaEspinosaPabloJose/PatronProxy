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

function demoActiva() {
  return document.body.classList.contains("con-demo");
}

// En modo demostración las peticiones salen de una en una, para poder seguirlas.
let colaDemo = Promise.resolve();

// Todas las peticiones de contenidos pasan por aquí: añade el rol y, si toca, la marca de demo.
function api(url, opciones = {}, rol = rolActual()) {
  const enviar = () => {
    const cabeceras = { ...opciones.headers, "X-Rol": rol };
    if (demoActiva()) cabeceras["X-Demo"] = "1";
    return fetch(url, { ...opciones, headers: cabeceras });
  };
  if (!demoActiva()) return enviar();
  const respuesta = colaDemo.then(enviar);
  colaDemo = respuesta.then(() => {}, () => {});
  return respuesta;
}

// Resúmenes del listado: { id, titulo, isPhoto, visible }
let contenidos = [];
// Contenidos cuyo body ya se ha traído, por id
const cargados = new Map();

async function obtenerContenido(id) {
  if (!cargados.has(id)) {
    const respuesta = await api("/contenidos/" + id);
    if (!respuesta.ok) throw new Error(await respuesta.text());
    cargados.set(id, await respuesta.json());
  }
  return cargados.get(id);
}

// Pide el body de cada contenido cuando su hueco entra en pantalla
const observador = new IntersectionObserver((entradas) => {
  for (const entrada of entradas) {
    if (!entrada.isIntersecting) continue;
    observador.unobserve(entrada.target);
    rellenar(entrada.target);
  }
});

async function rellenar(hueco) {
  try {
    const contenido = await obtenerContenido(Number(hueco.dataset.id));
    hueco.replaceWith(crearBody(contenido));
  } catch (e) {
    console.error(e);
    hueco.textContent = "No se ha podido cargar este contenido";
  }
}

function crearBody(contenido) {
  if (!contenido.isPhoto) return crear("p", "", contenido.body);
  const imagen = document.createElement("img");
  imagen.alt = contenido.titulo;
  // Con fetch en lugar de src directo, para poder enviar el rol
  api("/imagenes/" + contenido.id)
    .then(async (respuesta) => {
      if (!respuesta.ok) throw new Error(await respuesta.text());
      const url = URL.createObjectURL(await respuesta.blob());
      imagen.addEventListener("load", () => URL.revokeObjectURL(url), { once: true });
      imagen.src = url;
    })
    .catch((e) => {
      console.error(e);
      imagen.replaceWith(crear("p", "error", "No se ha podido cargar la imagen"));
    });
  return imagen;
}

async function editar(id) {
  try {
    await obtenerContenido(id);
  } catch (e) {
    alert("No se ha podido abrir el contenido: " + e.message);
    return;
  }
  if (rolActual() !== "profesor" || enEdicion !== null) return;
  enEdicion = id;
  pintar();
}
// null: sin formulario abierto; "nuevo": añadiendo; número: id del contenido en edición
let enEdicion = null;

function crear(etiqueta, clase, texto) {
  const elemento = document.createElement(etiqueta);
  if (clase) elemento.className = clase;
  if (texto !== undefined) elemento.textContent = texto;
  return elemento;
}

function crearBoton(texto, clase, accion) {
  const boton = crear("button", "boton " + clase, texto);
  boton.type = "button";
  if (accion) boton.addEventListener("click", accion);
  return boton;
}

// Construye el elemento de un contenido.
// Formato: { id: int, titulo: String, isPhoto: bool, body: String }.
// Si isPhoto es true, body es el nombre de la imagen; si no, el texto completo.
function crearElementoContenido(contenido) {
  const articulo = crear("article", "contenido");
  articulo.appendChild(crear("h2", "", contenido.titulo));
  if (!contenido.visible) {
    articulo.classList.add("oculto");
    articulo.appendChild(crear("span", "etiqueta-oculto", "Oculto al alumnado"));
  }

  if (cargados.has(contenido.id)) {
    articulo.appendChild(crearBody(cargados.get(contenido.id)));
  } else {
    const hueco = crear("div", "hueco", "Cargando…");
    hueco.dataset.id = contenido.id;
    articulo.appendChild(hueco);
  }

  if (rolActual() === "profesor" && enEdicion === null) {
    const acciones = crear("div", "acciones");
    acciones.append(
      crearBoton("Editar", "secundario", () => editar(contenido.id)),
      crearBoton("Eliminar", "secundario", () => eliminar(contenido))
    );
    articulo.appendChild(acciones);
  }
  return articulo;
}

function campo(etiqueta, control) {
  const label = crear("label", "", etiqueta);
  label.appendChild(control);
  return label;
}

// Formulario para añadir (contenido = null) o editar un contenido.
function crearFormulario(contenido) {
  const articulo = crear("article", "contenido");
  const form = crear("form", "formulario");
  form.noValidate = true;

  const titulo = document.createElement("input");
  titulo.value = contenido ? contenido.titulo : "";

  const tipo = document.createElement("select");
  tipo.add(new Option("Texto", "texto"));
  tipo.add(new Option("Imagen", "imagen"));
  tipo.value = contenido && contenido.isPhoto ? "imagen" : "texto";

  const texto = document.createElement("textarea");
  texto.value = contenido && !contenido.isPhoto ? contenido.body : "";
  const campoTexto = campo("Texto", texto);

  const fichero = document.createElement("input");
  fichero.type = "file";
  fichero.accept = ".png,.jpg,.jpeg,.gif,.webp";
  const campoImagen = campo("Imagen", fichero);
  if (contenido && contenido.isPhoto) {
    campoImagen.appendChild(crear("small", "",
      `Imagen actual: ${contenido.body}. Elige otro fichero solo si quieres cambiarla.`));
  }

  const ajustarTipo = () => {
    campoTexto.hidden = tipo.value !== "texto";
    campoImagen.hidden = tipo.value !== "imagen";
  };
  tipo.addEventListener("change", ajustarTipo);
  ajustarTipo();

  const visible = document.createElement("input");
  visible.type = "checkbox";
  visible.checked = contenido ? contenido.visible : true;
  const campoVisible = crear("label", "casilla");
  campoVisible.append(visible, document.createTextNode("Visible para el alumnado"));

  const error = crear("div", "error");
  error.setAttribute("role", "alert");

  const guardar = crearBoton("Guardar", "");
  guardar.type = "submit";
  const acciones = crear("div", "acciones");
  acciones.append(crearBoton("Cancelar", "secundario", () => { enEdicion = null; pintar(); }), guardar);

  form.append(campo("Título", titulo), campo("Tipo", tipo), campoTexto, campoImagen, campoVisible, error, acciones);
  form.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    error.textContent = "";
    guardar.disabled = true;

    const esImagen = tipo.value === "imagen";
    const query = new URLSearchParams({ titulo: titulo.value, isPhoto: esImagen, visible: visible.checked });
    let cuerpo = texto.value;
    if (esImagen) {
      cuerpo = fichero.files[0] || "";
      if (fichero.files[0]) query.set("nombre", fichero.files[0].name);
    }
    try {
      const respuesta = await api(
        "/contenidos" + (contenido ? "/" + contenido.id : "") + "?" + query,
        {
          method: contenido ? "PUT" : "POST",
          headers: { "Content-Type": "application/octet-stream" },
          body: cuerpo,
        });
      if (!respuesta.ok) throw new Error(await respuesta.text());
      enEdicion = null;
      await cargarContenidos();
    } catch (e) {
      error.textContent = "No se ha podido guardar: " + e.message;
      guardar.disabled = false;
    }
  });

  articulo.appendChild(form);
  return articulo;
}

async function eliminar(contenido) {
  if (!confirm(`¿Seguro que quieres eliminar "${contenido.titulo}"?`)) return;
  try {
    const respuesta = await api("/contenidos/" + contenido.id, { method: "DELETE" });
    if (!respuesta.ok) throw new Error(await respuesta.text());
  } catch (e) {
    alert("No se ha podido eliminar: " + e.message);
  }
  await cargarContenidos();
}

function pintar() {
  const elementos = contenidos.map((c) =>
    c.id === enEdicion ? crearFormulario(cargados.get(c.id)) : crearElementoContenido(c));
  if (enEdicion === "nuevo") elementos.push(crearFormulario(null));
  observador.disconnect();
  lista.replaceChildren(...elementos);
  lista.querySelectorAll(".hueco").forEach((hueco) => observador.observe(hueco));

  mensajeEstado.textContent = "Todavía no hay contenidos en este curso";
  estado.hidden = elementos.length > 0;
  botonAnadir.hidden = rolActual() !== "profesor" || enEdicion !== null;
}

let numeroDeCarga = 0;

async function cargarContenidos() {
  const carga = ++numeroDeCarga;
  try {
    const respuesta = await api("/contenidos");
    if (!respuesta.ok) throw new Error(`HTTP ${respuesta.status}`);
    const recibidos = await respuesta.json();
    if (carga !== numeroDeCarga) return; // hay una carga más reciente
    contenidos = recibidos;
    cargados.clear();
    cargaCorrecta = true;
    pintar();
  } catch (e) {
    console.error(e);
    if (carga !== numeroDeCarga) return;
    cargaCorrecta = false;
    lista.replaceChildren();
    mensajeEstado.textContent = "No se han podido cargar los contenidos";
    estado.hidden = false;
    botonAnadir.hidden = true;
  }
}

botonAnadir.addEventListener("click", () => { enEdicion = "nuevo"; pintar(); });

document.querySelectorAll('input[name="rol"]').forEach((opcion) =>
  opcion.addEventListener("change", () => {
    try { localStorage.setItem(CLAVE_ROL, rolActual()); } catch (e) {}
    enEdicion = null;
    // El listado depende del rol: hay contenidos ocultos al alumnado
    cargarContenidos();
  })
);

restaurarRol();
cargarContenidos();