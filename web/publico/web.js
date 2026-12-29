'use strict';
const $ = (s) => document.querySelector(s);
const todos = (s) => [...document.querySelectorAll(s)];

// Copiar direcciones
async function copiar(texto) {
  try {
    await navigator.clipboard.writeText(texto);
    return true;
  } catch {
    // Navegadores sin permiso de portapapeles
    const t = document.createElement('textarea');
    t.value = texto;
    document.body.append(t);
    t.select();
    const bien = document.execCommand('copy');
    t.remove();
    return bien;
  }
}
for (const b of todos('[data-copiar]')) {
  const antes = b.textContent;
  let reloj;
  b.setAttribute('aria-live', 'polite');
  b.addEventListener('click', async () => {
    b.textContent = (await copiar(b.dataset.copiar)) ? '¡Copiado!' : b.dataset.copiar;
    clearTimeout(reloj);
    reloj = setTimeout(() => { b.textContent = antes; }, 2000);
  });
}

// Estado del servidor. Si no se sabe (null), no se enseña nada.
const estado = $('#estado');
async function mirar() {
  if (document.hidden) return;
  let e;
  try {
    e = await (await fetch('/api/estado')).json();
  } catch {
    return;
  }
  estado.hidden = e.enLinea === null;
  estado.classList.toggle('si', e.enLinea === true);
  const nuevo = e.enLinea ? `${e.jugadores} de ${e.maximo} jugando` : 'Servidor no disponible';
  const texto = estado.querySelector('span');
  if (texto.textContent !== nuevo) texto.textContent = nuevo;
}
mirar();
setInterval(mirar, 30_000);
document.addEventListener('visibilitychange', mirar);

// Sitios de la ciudad
$('#ciudad').classList.add('viva');
function elegir(id, mover) {
  for (const c of todos('.chincheta')) c.setAttribute('aria-pressed', c.dataset.sitio === id);
  for (const s of todos('.sitios article')) s.classList.toggle('elegido', s.id === id);
  const sitios = $('.sitios');
  if (mover) sitios.scrollTo({ left: document.getElementById(id).offsetLeft - sitios.offsetLeft - parseFloat(getComputedStyle(sitios).paddingLeft) });
}
for (const c of todos('.chincheta')) c.addEventListener('click', () => elegir(c.dataset.sitio, true));
elegir('s-plaza');

// La Calvomática de prueba: los mismos gorros que en el juego
const GORROS = [
  ['ducha', 'Gorro de ducha', 'Por si vuelve a crecer.'], ['pato', 'Patito de cabecera', 'Recuerdo de la infancia.'], ['peine', 'Peine clavado', 'Un intento con más valor que éxito.'],
  ['gafas', 'Gafas de calvo distinguido', 'La actitud es la mitad del estilo.'], ['afro', 'Afro de los setenta', 'Un recuerdo de otra época.'], ['copa', 'Chistera de la casa', 'Calvo, pero con clase.'],
  ['helice', 'Gorra con hélice', 'No vuela, pero se ha intentado.'], ['corona', 'Corona del Rey Calvo', 'Pesa más que una melena.'], ['halo', 'Halo de San Calvo', 'Patrón de las cabezas pulidas.'],
];
let bolsa = [];
function animar(que, clase) {
  que.classList.remove(clase);
  void que.offsetWidth; // para que la animación vuelva a empezar
  que.classList.add(clase);
}
$('#tirar').addEventListener('click', async () => {
  // Salen todos antes de repetir.
  if (!bolsa.length) bolsa = [...GORROS].sort(() => Math.random() - 0.5);
  const [clave, nombre, frase] = bolsa.pop();
  animar($('.maquina'), 'saca');
  const gorro = $('#gorro');
  gorro.src = `/img/gorro-${clave}.webp`;
  await gorro.decode().catch(() => {});
  animar(gorro, 'cae');
  $('#premio b').textContent = nombre;
  $('#premio span').textContent = frase;
});

// Modpack: lo mejor para cada sistema, primero
const ORDEN = { windows: ['programa', 'zip', 'prism'], mac: ['prism', 'zip'], linux: ['prism', 'zip'] };
const sistemas = $('.sistemas');
if (sistemas) {
  const u = navigator.userAgent;
  const movil = /Android|iPhone|iPad/.test(u) || (/Macintosh/.test(u) && navigator.maxTouchPoints > 1);
  const poner = (sistema) => {
    for (const b of sistemas.children) b.setAttribute('aria-pressed', b.dataset.sistema === sistema);
    let antes = $('#en-movil');
    for (const caja of todos('.instalar')) caja.hidden = !ORDEN[sistema].includes(caja.id.slice(2));
    ORDEN[sistema].forEach((nombre, i) => {
      const caja = document.getElementById('i-' + nombre);
      caja.classList.toggle('primera', i === 0);
      antes.after(caja);
      antes = caja;
    });
  };
  for (const b of sistemas.children) b.addEventListener('click', () => poner(b.dataset.sistema));
  sistemas.hidden = false;
  $('#en-movil').hidden = !movil;
  poner(/Macintosh/.test(u) && !movil ? 'mac' : /Linux|X11|CrOS/.test(u) && !movil ? 'linux' : 'windows');
  // El enlace de Prism lleva la dirección completa del paquete en esta misma web.
  const prism = $('#prism');
  prism.href = 'prismlauncher://import?url=' + encodeURIComponent(new URL(prism.dataset.paquete, location));
}

// Fotos en grande
const visor = $('#visor');
if (visor) {
  $('.galeria').addEventListener('click', (ev) => {
    const foto = ev.target.closest('.foto');
    if (!foto || ev.ctrlKey || ev.metaKey) return;
    ev.preventDefault();
    visor.querySelector('img').src = foto.href;
    visor.querySelector('img').alt = foto.querySelector('img').alt;
    visor.querySelector('p').textContent = foto.querySelector('span')?.textContent || '\u00a0';
    visor.showModal();
  });
  visor.addEventListener('click', (ev) => {
    if (ev.target === visor || ev.target.closest('button')) visor.close();
  });
}
