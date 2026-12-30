'use strict';
const $ = (s, donde = document) => donde.querySelector(s);
const todos = (s, donde = document) => [...donde.querySelectorAll(s)];
const crear = (que, clase, ...dentro) => { const e = document.createElement(que); if (clase) e.className = clase; e.append(...dentro); return e; };
const quieto = matchMedia('(prefers-reduced-motion: reduce)');
const alVer = (que, hacer, margen = '0px') => {
  const o = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { o.disconnect(); hacer(); } }, { rootMargin: margen });
  o.observe(que);
};
// Una animación de CSS que tiene que volver a empezar
function animar(que, clase) {
  que.classList.remove(clase);
  void que.offsetWidth;
  que.classList.add(clase);
}
// Listas de las que se elige una cosa con las flechas: el paisaje y el personaje
const girar = (caja, cuantos, hacer) => { for (const b of todos('[data-paso]', caja)) b.addEventListener('click', () => hacer((i) => (i + Number(b.dataset.paso) + cuantos) % cuantos)); };

/* --- Estado del servidor. Si no se sabe (null), no se enseña nada --- */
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
  const texto = $('span', estado);
  if (texto.textContent !== nuevo) texto.textContent = nuevo;
}
mirar();
setInterval(mirar, 30_000);
document.addEventListener('visibilitychange', mirar);

/* --- El sistema del ordenador que nos visita: su descarga, su aviso y las demás formas de instalar que le sirven --- */
const u = navigator.userAgent;
const movil = /Android|iPhone|iPad/.test(u) || (/Macintosh/.test(u) && navigator.maxTouchPoints > 1);
const ORDEN = { windows: ['programa', 'zip', 'prism'], mac: ['prism', 'zip'], linux: ['prism', 'zip'] };
const sistemas = $('.sistemas');
const otras = $('.otras');
// Si no se conoce la última versión, el enlace lleva a su página en GitHub: no empieza ninguna descarga.
const directo = (a) => /^https?:/.test(a.protocol) && a.origin !== location.origin && !a.pathname.endsWith('/latest');
const botones = [$('.menu .bajar'), ...todos('[data-bajar]')];
let sistema;
function poner(nuevo) {
  sistema = nuevo;
  for (const b of sistemas.children) b.setAttribute('aria-pressed', b.dataset.sistema === sistema);
  for (const parte of todos('[data-para]')) parte.hidden = parte.dataset.para !== sistema;
  const descarga = $(`.bajada [data-para="${sistema}"] a`);
  for (const a of botones) { if (movil) a.textContent = 'Enviar a mi ordenador'; else a.href = descarga.href; }
  $('#reintento a').href = descarga.href;
  $('.vista.aviso')?.remove();
  if (otras) {
    for (const caja of todos('.instalar', otras)) caja.hidden = !ORDEN[sistema].includes(caja.id.slice(2));
    $('.detalles').before(...ORDEN[sistema].map((nombre) => document.getElementById('i-' + nombre)));
  }
}
for (const b of sistemas.children) b.addEventListener('click', () => { poner(b.dataset.sistema); if (elegida === 'aviso') ver('aviso'); });
sistemas.hidden = false;
$('#bajada').hidden = movil;
$('#en-movil').hidden = !movil;

/* --- La pantalla gigante: pasa las pantallas del launcher y enseña lo que abre cada opción del menú --- */
const pantalla = $('#pantalla');
const principal = $('.vista', pantalla);
const FOTOS = { skins: '/img/pantalla-skins.webp', preparando: '/img/pantalla-preparando.webp', noche: '/img/pantalla-noche.webp', ciudad: '/fotos/06-la-ciudad-desde-el-aire.webp', guia: '/img/pantalla-guia.webp' };
const PASE = ['jugar', 'preparando', 'ciudad', 'skins', 'noche']; // Se pulsa «Jugar», se instala y se entra en la ciudad
const dato = (texto) => crear('span', 'dato', texto);
const servidor = (nombre, detalle) => {
  const icono = new Image(64, 64), titulo = crear('strong', '', 'CalvosCraft');
  icono.src = '/img/icono.png';
  icono.alt = '';
  return crear('div', 'fila', icono, crear('span', '', titulo, detalle), nombre);
};
const CUADROS = {
  aviso: () => [crear('b', '', { windows: 'Abre el archivo y acepta el aviso', mac: 'Así se abre en Mac', linux: 'Así se abre en Linux' }[sistema]), $(`#instalar [data-para="${sistema}"] .avisos`)?.cloneNode(true) || ''],
  habitual: () => [crear('b', '', 'Multijugador'), servidor('Java', 'La ciudad más calva de Minecraft'), 'Añade el servidor con esta dirección:', dato($('#habitual .copia b').textContent)],
  movil: () => [crear('b', '', 'Añadir servidor'), servidor('Bedrock', 'Desde el móvil o la tablet'), ...todos('#movil .copia b').map((b) => dato(b.textContent))],
};
const vistas = { jugar: principal };
let elegida = 'jugar', vez = 0;
async function ver(cual) {
  elegida = cual;
  let v = vistas[cual];
  if (!v?.isConnected) {
    if (CUADROS[cual]) {
      v = crear('div', `vista cuadro ${cual}`, ...CUADROS[cual]());
    } else {
      v = crear('img', 'vista');
      v.alt = '';
      v.src = FOTOS[cual];
      if (!(await v.decode().then(() => true, () => false))) return;
    }
    v.setAttribute('aria-hidden', 'true'); // Lo mismo está explicado más abajo
    if (vistas[cual]?.isConnected) v = vistas[cual];
    else pantalla.append(vistas[cual] = v);
    void v.offsetWidth;
  }
  if (elegida !== cual) return;
  for (const o of Object.values(vistas)) o.classList.toggle('ve', o === v);
  pantalla.classList.toggle('pulsa', cual === 'jugar' && !quieto.matches && !movil);
}
const opciones = todos('.opciones a');
const senalada = () => opciones.find((a) => a.matches(':hover, :focus-visible'))?.dataset.vista;
let bajando = false; // Tras empezar la descarga, la pantalla se queda con los pasos
for (const a of opciones) {
  for (const que of ['pointerenter', 'focus']) a.addEventListener(que, () => { if (a.dataset.vista) ver(a.dataset.vista); });
  for (const que of ['pointerleave', 'blur']) a.addEventListener(que, () => { if (!senalada()) ver(bajando ? 'aviso' : PASE[vez]); });
}
setInterval(() => {
  if (quieto.matches || document.hidden || bajando || senalada() || pantalla.matches(':hover') || scrollY > innerHeight * 0.6 || navigator.connection?.saveData) return;
  vez = (vez + 1) % PASE.length;
  ver(PASE[vez]);
}, 6000);

poner(/Macintosh/.test(u) && !movil ? 'mac' : /Linux|X11|CrOS/.test(u) && !movil ? 'linux' : 'windows');

// Con las flechas se recorre el menú, como en el juego. Fuera de él, la página se desplaza como siempre.
document.addEventListener('keydown', (ev) => {
  if (!['ArrowDown', 'ArrowUp'].includes(ev.key) || ev.ctrlKey || ev.metaKey || ev.altKey || ev.shiftKey) return;
  const menu = [$(movil ? '#enviar' : `.bajada [data-para="${sistema}"] a`), ...opciones], i = menu.indexOf(document.activeElement);
  if (i < 0 && (document.activeElement !== document.body || scrollY > 40 || ev.key === 'ArrowUp')) return;
  const siguiente = menu[i < 0 ? 0 : i + (ev.key === 'ArrowDown' ? 1 : -1)];
  if (!siguiente) return;
  ev.preventDefault();
  siguiente.focus();
});

// Paisaje
const HORAS = [['Mañana', 'manana'], ['Atardecer', 'atardecer'], ['Noche', 'noche']];
const paisaje = $('#paisaje'), fondo = $('.escena .fondo');
let hora = 1, capa;
async function amanecer(nueva) {
  hora = nueva;
  publico.classList.remove('ve');
  $('b', paisaje).textContent = HORAS[hora][0];
  const img = crear('img', 'fondo otra'), media = matchMedia('(max-width: 1500px) and (max-resolution: 1.2dppx)').matches;
  img.alt = '';
  img.src = `/img/cine-${HORAS[hora][1]}${media ? '-media' : ''}.webp`;
  await img.decode().catch(() => {});
  if (hora !== nueva) return;
  const antes = capa;
  capa = img;
  publico.before(img);
  void img.offsetWidth;
  img.classList.add('ve');
  setTimeout(() => { antes?.remove(); if (hora === nueva) animarPlaza(); }, 800);
}
// El público se mueve: encima de la imagen fija se ponen los mismos vecinos, en tiras de cuadros. Sin ellas, la plaza se ve igual
const publico = crear('div', 'publico'), estrecha = matchMedia('(max-width: 900px)');
publico.setAttribute('aria-hidden', 'true');
async function animarPlaza() {
  const n = estrecha.matches ? 'movil' : HORAS[hora][1];
  publico.className = 'publico';
  if (quieto.matches || navigator.connection?.saveData) return;
  const tiras = Array.from({ length: n === 'movil' ? 6 : 5 }, (_, i) => { const t = crear('img', `tira p${i}`); t.alt = ''; t.src = `/img/plaza-${n}-${i}.webp`; return t; });
  if (!(await Promise.all(tiras.map((t) => t.decode())).then(() => true, () => false))) return;
  if (n !== (estrecha.matches ? 'movil' : HORAS[hora][1]) || quieto.matches) return;
  publico.replaceChildren(...tiras);
  publico.className = `publico ve ${n === 'movil' ? 'movil' : ''}`;
}
pantalla.before(publico);
for (const m of [estrecha, quieto]) m.addEventListener('change', animarPlaza);
if (document.readyState === 'complete') animarPlaza(); else addEventListener('load', animarPlaza);
paisaje.hidden = false;
girar(paisaje, HORAS.length, (paso) => amanecer(paso(hora)));

/* --- El launcher: un vídeo recorre sus funciones y la lista lo acompaña. Sin vídeo, cada función enseña su foto --- */
const funciones = $('#funciones'), marcoLauncher = $('#muestra-launcher'), usos = todos('li', funciones);
const fotosUso = new Map([[usos.at(-1), $('img', marcoLauncher)]]);
let uso = -1, demo = null;
function marcar(i) {
  uso = i;
  usos.forEach((o, j) => { o.classList.toggle('actual', i === j); $('button', o).setAttribute('aria-pressed', i === j); });
}
async function verFoto(i) {
  marcar(i);
  const li = usos[i];
  let foto = fotosUso.get(li);
  if (!foto) {
    foto = crear('img');
    foto.alt = '';
    foto.src = li.dataset.foto;
    fotosUso.set(li, foto);
    marcoLauncher.append(foto);
  }
  await foto.decode().catch(() => {});
  if (uso === i) for (const f of fotosUso.values()) f.classList.toggle('ve', f === foto);
}
const desde = usos.map((li) => Number(li.dataset.desde));
/** La función que se está viendo, con su línea por el punto en que va el vídeo. */
function acompanar(salto) {
  const t = demo.currentTime, i = desde.findLastIndex((d) => t >= d - 0.05);
  if (i === uso && salto !== true) return;
  usos[i].style.setProperty('--dura', `${(desde[i + 1] ?? demo.duration) - desde[i]}s`);
  usos[i].style.setProperty('--va', `${desde[i] - t}s`);
  marcar(-1); // Para que la línea vuelva a empezar
  void funciones.offsetWidth;
  marcar(i);
}
usos.forEach((li, i) => {
  const h = $('h3', li), boton = crear('button', '', ...h.childNodes);
  boton.type = 'button';
  h.append(boton);
  boton.addEventListener('click', () => {
    if (!demo) return verFoto(i);
    demo.currentTime = desde[i];
    demo.play();
  });
});
funciones.classList.add('viva');
marcar(0);
if (quieto.matches || navigator.connection?.saveData) verFoto(0);
else alVer(marcoLauncher, () => {
  const video = crear('video'), pausa = crear('button', 'pausa');
  Object.assign(video, { muted: true, loop: true, playsInline: true, preload: 'auto', src: marcoLauncher.dataset[innerWidth <= 640 ? 'videoMovil' : 'video'] });
  video.setAttribute('aria-hidden', 'true');
  pausa.type = 'button';
  const alPausar = () => {
    funciones.classList.toggle('parada', video.paused);
    pausa.classList.toggle('sigue', video.paused);
    pausa.setAttribute('aria-label', video.paused ? 'Reanudar la demostración' : 'Detener la demostración');
  };
  let detenido = false;
  pausa.addEventListener('click', () => { detenido = !video.paused; if (detenido) video.pause(); else video.play(); });
  video.addEventListener('playing', () => {
    if (!demo) {
      demo = video;
      video.classList.add('ve');
      marcoLauncher.append(pausa);
      funciones.classList.add('pasa');
      video.addEventListener('timeupdate', acompanar);
      video.addEventListener('seeked', () => acompanar(true));
      acompanar(true);
    }
    detenido = false;
    alPausar();
  });
  video.addEventListener('pause', alPausar);
  // Fuera de la vista no se reproduce
  new IntersectionObserver(([e]) => { if (!e.isIntersecting) video.pause(); else if (!detenido) video.play().catch(() => { if (!demo) verFoto(0); }); }).observe(marcoLauncher);
  marcoLauncher.append(video);
}, '0px 0px 25% 0px');

/* --- Misión principal: cada objetivo abre su detalle --- */
const objetivos = $('#objetivos'), pasos = todos(':scope > li', objetivos);
objetivos.classList.add('viva');
const ir = (paso) => { for (const p of pasos) { p.classList.toggle('actual', p === paso); $('h3 button', p).setAttribute('aria-expanded', p === paso); } };
for (const paso of pasos) {
  const h = $('h3', paso), boton = crear('button', '', ...h.childNodes);
  boton.type = 'button';
  h.append(boton);
  boton.addEventListener('click', () => ir(paso));
}
ir($('#instalar'));
// Al descargar, sin salir de la página, se enseña cómo abrir el archivo
function ensenarPasos(empezada) {
  ir($('#instalar'));
  const titulo = $('#t-mision');
  if (empezada) {
    bajando = true;
    titulo.textContent = titulo.dataset.empezada;
    $('#reintento').hidden = false;
    pasos[0].classList.add('hecho');
    ver('aviso');
  }
  titulo.tabIndex = -1;
  titulo.focus({ preventScroll: true });
  $('#entrar').scrollIntoView();
}
for (const a of [...todos('[data-descarga]'), ...botones]) a.addEventListener('click', () => { if (directo(a)) ensenarPasos(true); });
if (location.hash === '#instalar') ensenarPasos(false);
for (const a of todos('a[href="#instalar"]')) a.addEventListener('click', (ev) => { ev.preventDefault(); ensenarPasos(false); });

// En el móvil, el enlace se manda al ordenador
for (const b of [$('#enviar'), ...(movil ? botones : [])]) b.addEventListener('click', async (ev) => {
  const rotulo = $('b', b) || b, url = $('#enviar').dataset.enlace;
  ev.preventDefault();
  if (navigator.share) return navigator.share({ title: document.title, url }).catch(() => {});
  rotulo.textContent = (await copiar(url)) ? 'Enlace copiado' : url;
  setTimeout(() => { rotulo.textContent = 'Enviar a mi ordenador'; }, 2500);
});

/* --- Pantalla de carga: se llena al llegar a ella, y los consejos se turnan --- */
const avance = $('#avance'), fases = todos('ol li', avance);
const NOMBRES = ['Descargando los mods', 'Instalando Java', 'Descargando Minecraft', 'Abriendo el juego', 'Todo listo']; // en el orden del launcher
function cargar(tanto) {
  const fase = Math.min(3, Math.floor(tanto / 25));
  avance.style.setProperty('--va', tanto + '%');
  $('.fase b', avance).textContent = NOMBRES[tanto >= 100 ? 4 : fase];
  $('.fase span', avance).textContent = tanto + '\u00a0%';
  fases.forEach((f, i) => { f.classList.toggle('ya', i < fase || tanto >= 100); f.classList.toggle('va', i === fase && tanto < 100); });
}
if (!quieto.matches) {
  cargar(0);
  alVer(avance, () => {
    let tanto = 0;
    const reloj = setInterval(() => {
      tanto = Math.min(100, tanto + 1 + Math.round(Math.random() * 3));
      cargar(tanto);
      if (tanto >= 100) clearInterval(reloj);
    }, 160);
  }, '0px 0px -20% 0px');
}
const consejos = todos('#consejos li'), consejo = $('.consejo');
let turno = 0;
consejo.classList.add('viva');
consejos[0].classList.add('ve');
setInterval(() => {
  if (document.hidden || consejo.matches(':hover, :focus-within')) return;
  consejos[turno].classList.remove('ve');
  turno = (turno + 1) % consejos.length;
  consejos[turno].classList.add('ve');
}, 7000);

/* --- Elige tu personaje --- */
const reparto = todos('.reparto li'), selector = $('.selector');
let quien = reparto.findIndex((p) => p.classList.contains('elegido'));
const elegirSkin = (i) => {
  quien = i;
  reparto.forEach((p, j) => p.classList.toggle('elegido', i === j));
  $('b', selector).textContent = $('img', reparto[i]).alt;
};
reparto.forEach((p, i) => p.addEventListener('click', () => elegirSkin(i)));
girar(selector, reparto.length, (paso) => elegirSkin(paso(quien)));
selector.hidden = false;

// Con y sin shaders
const mando = $('.cotejo input');
mando.hidden = false;
mando.addEventListener('input', () => $('.cotejo').style.setProperty('--corte', mando.value + '%'));

/* --- Mapa --- */
$('#ciudad').classList.add('viva');
function elegir(id) {
  for (const c of todos('.chincheta')) c.setAttribute('aria-pressed', c.dataset.sitio === id);
  for (const s of todos('.sitios article')) s.classList.toggle('elegido', s.id === id);
}
for (const c of todos('.chincheta')) c.addEventListener('click', () => elegir(c.dataset.sitio));
elegir('s-plaza');

/* --- Diálogo --- */
const caja = $('#caja'), frase = $('.frase', caja), retrato = $('#retrato'), RETRATO = { src: retrato.src, alt: retrato.alt };
let hablando;
function decir(texto) { // La frase aparece letra a letra; quien usa un lector de pantalla la recibe entera
  clearInterval(hablando);
  if (quieto.matches) return frase.replaceChildren(texto);
  const visto = crear('span'), resto = crear('span', 'pendiente', texto);
  frase.replaceChildren(visto, resto);
  let n = 0;
  hablando = setInterval(() => {
    n += 2;
    visto.textContent = texto.slice(0, n);
    resto.textContent = texto.slice(n);
    if (n >= texto.length) clearInterval(hablando);
  }, 28);
}
for (const b of todos('#elenco button')) {
  b.addEventListener('click', async () => {
    const { quien: id, oficio, frase: texto } = b.dataset, nombre = $('img', b).alt, ivy = id === 'ivy';
    for (const o of todos('#elenco button')) o.setAttribute('aria-pressed', o === b);
    $('.nombre b', caja).textContent = nombre;
    $('.nombre span', caja).textContent = oficio;
    $('.respuestas', caja).classList.toggle('callada', !ivy);
    decir(texto);
    const src = ivy ? RETRATO.src : `/img/v-${id}.webp`, foto = new Image();
    foto.src = src;
    await foto.decode().catch(() => {}); // Hasta que no está, sigue el anterior
    if (b.getAttribute('aria-pressed') !== 'true') return;
    retrato.src = src;
    retrato.alt = ivy ? RETRATO.alt : `${nombre}, ${oficio}`;
    retrato.classList.toggle('ivy', ivy);
    animar(retrato, 'sale');
  });
}
for (const a of todos('[data-dice]')) a.addEventListener('click', (ev) => { if (ev.ctrlKey || ev.metaKey) return; ev.preventDefault(); decir(a.dataset.dice); });

/* --- La Calvomática de prueba: los mismos gorros que en el juego --- */
const GORROS = [
  ['ducha', 'Gorro de ducha', 'Por si vuelve a crecer.'], ['pato', 'Patito de cabecera', 'Recuerdo de la infancia.'], ['peine', 'Peine clavado', 'Un intento con más valor que éxito.'],
  ['gafas', 'Gafas de calvo distinguido', 'La actitud es la mitad del estilo.'], ['afro', 'Afro de los setenta', 'Un recuerdo de otra época.'], ['copa', 'Chistera de la casa', 'Calvo, pero con clase.'],
  ['helice', 'Gorra con hélice', 'No vuela, pero se ha intentado.'], ['corona', 'Corona del Rey Calvo', 'Pesa más que una melena.'], ['halo', 'Halo de San Calvo', 'Patrón de las cabezas pulidas.'],
];
let bolsa = [];
$('#tirar').addEventListener('click', async () => {
  // Salen todos antes de repetir.
  if (!bolsa.length) bolsa = [...GORROS].sort(() => Math.random() - 0.5);
  const [clave, nombre, texto] = bolsa.pop();
  animar($('.maquina'), 'saca');
  const gorro = $('#gorro');
  gorro.src = `/img/gorro-${clave}.webp`;
  await gorro.decode().catch(() => {});
  animar(gorro, 'cae');
  $('#premio b').textContent = nombre;
  $('#premio span').textContent = texto;
});

/* --- Modpack en otros lanzadores --- */
if (otras) {
  for (const a of todos('a[href="#modpack"]')) a.addEventListener('click', () => { otras.open = true; });
  // El enlace de Prism lleva la dirección completa del paquete aunque se sirva desde esta misma web.
  const prism = $('#prism');
  prism.href = 'prismlauncher://import?url=' + encodeURIComponent(new URL(prism.dataset.paquete, location));
}

/* --- Fotos en grande --- */
const visor = $('#visor');
if (visor) {
  $('.galeria').addEventListener('click', (ev) => {
    const foto = ev.target.closest('.foto');
    if (!foto || ev.ctrlKey || ev.metaKey) return;
    ev.preventDefault();
    $('img', visor).src = foto.href;
    $('img', visor).alt = $('img', foto).alt;
    $('p', visor).textContent = $('span', foto)?.textContent || '\u00a0';
    visor.showModal();
  });
  visor.addEventListener('click', (ev) => {
    if (ev.target === visor || ev.target.closest('button')) visor.close();
  });
}
