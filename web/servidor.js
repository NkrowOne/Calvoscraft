'use strict';
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const crypto = require('node:crypto');
const { candidatas, crearEstado } = require('./estado');
const autores = require('./creditos');
const { anunciar, crearGitHub } = require('./github');
const tienda = require('./cupones');
const CATALOGO = require('./catalogo');

const PUBLICO = path.join(__dirname, 'publico');
const FOTOS = path.join(PUBLICO, 'fotos');
const DESCARGAS = process.env.DESCARGAS || path.join(__dirname, 'descargas');

const PUERTO = Number(process.env.PORT) || 8080;
const DIRECCION = process.env.DIRECCION || 'minecraft.calvos.gg';
// Sin «https://» no funcionan ni la descarga del launcher ni el botón de Prism: si falta en la variable, se añade.
const enlace = (d) => (/^https?:\/\//i.test(d) ? d : `https://${d}`).replace(/\/+$/, '');
const WEB = enlace((process.env.WEB_URL || '').trim() || DIRECCION);
const DISCORD = enlace((process.env.DISCORD_URL || '').trim() || 'calvos.gg/invite/p2eg-x');
const estado = crearEstado(candidatas(DIRECCION, process.env.MC_DIRECCION));
const cupones = tienda.crearCupones(process.env, WEB);

const TIPOS = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.txt': 'text/plain; charset=utf-8', '.json': 'application/json', '.svg': 'image/svg+xml', '.ico': 'image/x-icon', '.png': 'image/png',
  '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.webp': 'image/webp', '.mp4': 'video/mp4', '.woff2': 'font/woff2',
  '.mrpack': 'application/x-modrinth-modpack+zip', '.zip': 'application/zip', '.exe': 'application/vnd.microsoft.portable-executable',
};
const SEGURIDAD = {
  'Content-Security-Policy': "default-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
};

const escapar = (t) => String(t).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
/** El correo de quien vende, para escribirle. */
const CORREO = (c) => (c ? `<a href="mailto:${escapar(c)}">${escapar(c)}</a>` : '<i>(correo pendiente de indicar)</i>');
const listar = (carpeta) => {
  try {
    return fs.readdirSync(carpeta).sort((a, b) => a.localeCompare(b, 'es', { numeric: true }));
  } catch {
    return [];
  }
};

// --- Archivos ----------------------------------------------------------------------------------------------
// Solo se sirve lo que está en estas listas: una dirección inventada no puede salir de la carpeta.
const archivos = new Map();
const huellas = {};
for (const carpeta of ['', 'img', 'letras']) {
  for (const nombre of listar(path.join(PUBLICO, carpeta))) {
    const ruta = path.join(PUBLICO, carpeta, nombre);
    const tipo = TIPOS[path.extname(nombre).toLowerCase()];
    if (!tipo || nombre.endsWith('.html') || !fs.statSync(ruta).isFile()) continue;
    const url = path.posix.join('/', carpeta, nombre);
    huellas[url] = crypto.createHash('sha256').update(fs.readFileSync(ruta)).digest('hex').slice(0, 10);
    archivos.set(url, { ruta, tipo });
  }
}
const conHuella = (texto) => texto.replace(/(["'(]|, )(\/(?:img|letras|[\w-]+\.(?:css|js))[\w./-]*)(?=["') ])/g, (todo, antes, url) => (huellas[url] ? `${antes}${url}?v=${huellas[url]}` : todo));

/** Texto comprimido una sola vez. */
function comprimir(tipo, texto) {
  const cuerpo = Buffer.from(texto);
  return { tipo, cuerpo, br: zlib.brotliCompressSync(cuerpo), gzip: zlib.gzipSync(cuerpo, { level: 9 }) };
}
for (const [url, a] of archivos) {
  if (/\.(css|js|json)$/.test(url)) archivos.set(url, comprimir(a.tipo, conHuella(fs.readFileSync(a.ruta, 'utf8'))));
}

// --- Descargas ---------------------------------------------------------------------------------------------
let paquete = null;
try {
  paquete = JSON.parse(fs.readFileSync(path.join(DESCARGAS, 'datos.json'), 'utf8'));
} catch {
  console.warn('Sin modpack en', DESCARGAS, '- la web sale sin los botones de descarga');
}
for (const nombre of paquete ? listar(DESCARGAS) : []) {
  const tipo = TIPOS[path.extname(nombre)];
  if (tipo && nombre !== 'datos.json') archivos.set('/descargas/' + nombre, { ruta: path.join(DESCARGAS, nombre), tipo, descarga: !nombre.endsWith('.json') });
}

// Todo menos la receta del instalador, que cambia de contenido en la misma dirección, se sirve desde GitHub.
const anuncio = paquete && anunciar(paquete.version, listar(DESCARGAS)
  .filter((n) => archivos.has('/descargas/' + n) && n !== 'instalador.json')
  .map((nombre) => ({ nombre, datos: fs.readFileSync(path.join(DESCARGAS, nombre)) })));
const github = crearGitHub({
  versiones: process.env.GITHUB_VERSIONES || 'https://github.com/NkrowOne/CalvosCraft-Launcher/releases',
  api: process.env.GITHUB_API || 'https://api.github.com/repos/NkrowOne/CalvosCraft-Launcher/releases/latest',
  anuncio,
  alCambiar: () => rehacer(),
});
const descarga = (nombre) => github.modpack(nombre) || `/descargas/${nombre}`;
const completa = (nombre) => github.modpack(nombre) || `${WEB}/descargas/${nombre}`;

// Lo que lee CalvosCraft Launcher para instalar y actualizar el modpack.
const manifiesto = () => JSON.stringify({
  version: paquete.version,
  minecraft: paquete.minecraft,
  fabric_loader: paquete.fabric_loader,
  mrpack_url: completa(paquete.paquete),
  mrpack_sha512: paquete.sha512,
  mods_count: paquete.mods,
  size_mb: paquete.megas,
});

// --- Página ------------------------------------------------------------------------------------------------
const plantilla = fs.readFileSync(path.join(PUBLICO, 'index.html'), 'utf8');
const plantillaAyuda = fs.readFileSync(path.join(PUBLICO, 'ayuda.html'), 'utf8');
const plantillaCreditos = fs.readFileSync(path.join(PUBLICO, 'creditos.html'), 'utf8')
  .replace('{{MODS_MODPACK}}', () => autores.lista(autores.MODPACK))
  .replace('{{MODS_SERVIDOR}}', () => autores.lista(autores.SERVIDOR))
  .replace('{{MODS_OTROS}}', () => autores.lista(autores.OTROS));
const bedrock = process.env.BEDROCK_DIRECCION;

function galeria(fotos) {
  return fotos.map((f) => {
    const pie = path.parse(f).name.replace(/^\d+[\s._-]*/, '').replace(/[-_]+/g, ' ').trim();
    const texto = escapar(pie.charAt(0).toUpperCase() + pie.slice(1));
    const url = '/fotos/' + encodeURIComponent(f);
    return `<a class="foto" href="${url}"><img src="${url}" alt="${texto || 'Captura de CalvosCraft'}" loading="lazy" decoding="async">${texto ? `<span>${texto}</span>` : ''}</a>`;
  }).join('\n');
}

// Hasta la 1.1.1, macOS no dejaba abrir el launcher de ninguna manera: para Mac se ofrece desde la siguiente.
const MAC_DESDE = '1.3.0';
const numero = (version) => version.split('.').reduce((total, n) => total * 1000 + Number(n), 0);
const hayMac = (version) => !version || numero(version) >= numero(MAC_DESDE);

function componer(todas, base = plantilla) {
  // Las que ya salen en la página no se repiten en la galería.
  const fotos = todas.filter((f) => !plantilla.includes('/fotos/' + f));
  const windows = github.launcher('windows'), mac = hayMac(github.version());
  const partes = { mac, 'sin-mac': !mac, huella: Boolean(windows.sha256), bedrock: Boolean(bedrock), cupones: Boolean(cupones?.real), 'sin-cupones': !cupones?.real, fotos: fotos.length > 0, descargas: Boolean(paquete), 'sin-descargas': !paquete, firmado: Boolean(paquete?.instalador_firmado), 'sin-firma': !paquete?.instalador_firmado };
  const valores = {
    DIRECCION: escapar(DIRECCION),
    DISCORD: escapar(DISCORD),
    VERSION: escapar(paquete?.minecraft || '26.3'),
    BEDROCK_DIRECCION: escapar(bedrock || ''),
    BEDROCK_PUERTO: escapar(process.env.BEDROCK_PUERTO || '19132'),
    PAQUETE_URL: escapar(paquete ? descarga(paquete.paquete) : ''),
    MEGAS: escapar(paquete?.megas || ''),
    ZIP_URL: escapar(paquete ? descarga(paquete.zip) : ''),
    ZIP_MEGAS: escapar(paquete?.zip_megas || ''),
    INSTALADOR: escapar(paquete?.instalador || ''),
    INSTALADOR_URL: escapar(paquete ? descarga(paquete.instalador) : ''),
    INSTALADOR_MEGAS: escapar(paquete?.instalador_megas || ''),
    INSTALADOR_SHA256: escapar(paquete?.instalador_sha256 || ''),
    PRISM: escapar(`prismlauncher://import?url=${encodeURIComponent(completa(paquete?.paquete))}`),
    LAUNCHER_ARCHIVO: escapar(windows.megas ? decodeURIComponent(path.posix.basename(windows.url)) : 'CalvosCraft.Launcher_x64-setup.exe'),
    LAUNCHER_SHA256: windows.sha256 || '',
    LAUNCHER_VERSION: escapar(github.version() ? `Versión ${github.version()}` : 'Última versión'),
    ...Object.fromEntries(['windows', 'mac', 'linux'].flatMap((sistema) => {
      const { url, megas } = github.launcher(sistema);
      const clave = `LAUNCHER_${sistema.toUpperCase()}`;
      return [[clave, escapar(url)], [`${clave}_MEGAS`, megas ? `${megas} MB. ` : '']];
    })),
    WEB: escapar(WEB),
    CORREO: CORREO(cupones?.titular.TITULAR_CORREO),
    FOTOS: galeria(fotos),
  };
  // Un nombre tan largo solo se parte por sus separaciones, nunca por mitad de una palabra
  valores.LAUNCHER_ARCHIVO_PARTIDO = valores.LAUNCHER_ARCHIVO.replace(/[_-]|\.(?=[A-Z])/g, '$&<wbr>');
  return comprimir(TIPOS['.html'], rellenar(base, partes, valores));
}

/** Deja solo las partes que tocan y pone los valores, que ya vienen escapados. */
function rellenar(base, partes, valores) {
  const elegir = (texto) => texto.replace(/<!--si:([\w-]+)-->([\s\S]*?)<!--fin:\1-->/g, (_, parte, dentro) => (partes[parte] ? elegir(dentro) : ''));
  return conHuella(elegir(base).replace(/\{\{(\w+)\}\}/g, (_, clave) => valores[clave]));
}

// Las fotos se vuelven a mirar como mucho una vez por minuto: se pueden añadir sin reiniciar.
let pagina, listaFotos, mirarFotos = 0;
function portada() {
  if (Date.now() >= mirarFotos) {
    mirarFotos = Date.now() + 60_000;
    const fotos = listar(FOTOS).filter((f) => /\.(webp|png|jpe?g)$/i.test(f));
    if (fotos.join('/') !== listaFotos?.join('/')) {
      listaFotos = fotos;
      pagina = componer(fotos);
    }
  }
  return pagina;
}
portada();
let ayuda = componer([], plantillaAyuda);
const creditos = componer([], plantillaCreditos);

// Al publicarse una versión en GitHub cambian los enlaces.
function rehacer() {
  pagina = componer(listaFotos);
  ayuda = componer([], plantillaAyuda);
}

// --- Respuestas --------------------------------------------------------------------------------------------
function enviar(req, res, codigo, cabeceras, cuerpo) {
  res.writeHead(codigo, { ...SEGURIDAD, 'Content-Length': Buffer.byteLength(cuerpo), ...cabeceras });
  res.end(req.method === 'HEAD' ? undefined : cuerpo);
}

function enviarTexto(req, res, t, cache) {
  const acepta = req.headers['accept-encoding'] || '';
  const forma = /\bbr\b/.test(acepta) ? 'br' : /\bgzip\b/.test(acepta) ? 'gzip' : null;
  enviar(req, res, 200, { 'Content-Type': t.tipo, 'Cache-Control': cache, Vary: 'Accept-Encoding', ...(forma && { 'Content-Encoding': forma }) }, forma ? t[forma] : t.cuerpo);
}

function enviarArchivo(req, res, a, cache) {
  fs.stat(a.ruta, (error, info) => {
    if (error) return noEsta(req, res);
    const etag = `"${info.size.toString(16)}-${Math.floor(info.mtimeMs).toString(16)}"`;
    const cabeceras = { ...SEGURIDAD, 'Content-Type': a.tipo, 'Cache-Control': cache, ETag: etag };
    if (a.descarga) cabeceras['Content-Disposition'] = `attachment; filename="${path.basename(a.ruta)}"`;
    if (req.headers['if-none-match'] === etag) return res.writeHead(304, cabeceras).end();
    // Los vídeos se piden por trozos: Safari no los reproduce de otra manera
    const trozo = a.tipo.startsWith('video/') && /^bytes=(\d*)-(\d*)$/.exec(req.headers.range || '');
    let desde = 0, hasta = info.size - 1, codigo = 200;
    if (trozo && (trozo[1] || trozo[2])) {
      if (trozo[1]) [desde, hasta] = [Number(trozo[1]), Math.min(hasta, trozo[2] ? Number(trozo[2]) : hasta)];
      else desde = Math.max(0, info.size - Number(trozo[2]));
      if (desde > hasta) return res.writeHead(416, { ...cabeceras, 'Content-Range': `bytes */${info.size}` }).end();
      codigo = 206;
      cabeceras['Content-Range'] = `bytes ${desde}-${hasta}/${info.size}`;
    }
    if (a.tipo.startsWith('video/')) cabeceras['Accept-Ranges'] = 'bytes';
    res.writeHead(codigo, { ...cabeceras, 'Content-Length': hasta - desde + 1 });
    if (req.method === 'HEAD') return res.end();
    if (!info.size) return res.end();
    fs.createReadStream(a.ruta, { start: desde, end: hasta }).on('error', () => res.destroy()).pipe(res);
  });
}

const PERDIDO = conHuella('<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Te has perdido</title><meta name="theme-color" content="#120a24"><link rel="icon" href="/favicon.ico"><link rel="stylesheet" href="/estilo.css"></head><body class="perdido"><h1>¡Te has perdido!</h1><p>Esta página no existe.</p><a class="boton" href="/">Volver a la ciudad</a><a class="boton" href="/ayuda">Abrir la guía</a></body></html>');
function noEsta(req, res) {
  enviar(req, res, 404, { 'Content-Type': TIPOS['.html'] }, PERDIDO);
}

// --- Cupones -----------------------------------------------------------------------------------------------
const plantillaCupones = fs.readFileSync(path.join(PUBLICO, 'cupones.html'), 'utf8');
const plantillaCondiciones = fs.readFileSync(path.join(PUBLICO, 'condiciones.html'), 'utf8');
const PAGO = cupones && { 'Content-Security-Policy': SEGURIDAD['Content-Security-Policy'].replace("form-action 'none'", `form-action 'self' ${cupones.pagina}`), 'Cache-Control': 'no-store' };
const FECHA = new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Madrid' });
const HORA = new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'long', year: 'numeric', hour: 'numeric', minute: '2-digit', timeZone: 'Europe/Madrid' });
const EURO = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' });
const euros = (centimos) => EURO.format(centimos / 100);
/** El precio en grande, con los céntimos pequeños. */
const enGrande = (centimos) => euros(centimos).replace(/(\d+)(.+)/, '<b>$1</b><small>$2</small>');
const ASPECTOS = JSON.parse(fs.readFileSync(path.join(PUBLICO, 'aspectos.json'), 'utf8'));
const foto = (clave) => `/img/aspecto-${clave.replace('_', '-')}.webp`;
/** De los aspectos solo hace falta la forma cuando se ven en grande: el resto va ya en la página. */
const EXPOSITOR = ASPECTOS.map((a, i) => `<button type="button" aria-pressed="${a.clave === 'dragon_espada'}" data-n="${i}" data-nombre="${escapar(a.nombre)}" data-para="${a.para}" data-cupones="${tienda.cuantos(a.cupones)}" data-euros="${euros(tienda.minimo(a.cupones))}" data-que="${escapar(a.que)}"><img src="${foto(a.clave)}" alt="${escapar(a.nombre)}" width="360" height="360" loading="lazy" decoding="async"><span>${a.cupones}</span></button>`).join('\n');
const PRECIOS = Object.fromEntries([['SUELTO', enGrande(tienda.SUELTO)], ['SUELTO_LISO', euros(tienda.SUELTO)], ['SUELTO_CENTIMOS', tienda.SUELTO], ['SUELTOS', tienda.SUELTOS], ['PLAZO', tienda.PLAZO], ['IVA', tienda.IVA], ...Object.keys(tienda.PAQUETES).map(Number).flatMap((n) => [
  [`PRECIO_${n}`, enGrande(tienda.precio(n))], [`LISO_${n}`, euros(tienda.precio(n))], [`AHORRO_${n}`, euros(tienda.ahorro(n))],
  [`EJEMPLO_${n}`, (tienda.EJEMPLOS[n] || []).map((k) => `<img src="${foto(k)}" alt="" width="360" height="360" loading="lazy" decoding="async">`).join('')],
])]);
for (const [t, n] of Object.entries(tienda.PARCELAS)) Object.assign(PRECIOS, { [`CUPONES_${t.toUpperCase()}`]: tienda.cuantos(n), [`DESDE_${t.toUpperCase()}`]: euros(tienda.minimo(n)) });
/** Lo que cuestan los de un grupo del catálogo: «De 1 a 3 cupones (de 1,49 € a 4,47 €)». */
const ENTRE = (grupo) => {
  const [menos, mas] = [Math.min, Math.max].map((f) => f(...CATALOGO[grupo].map(([, n]) => n)));
  return `De ${menos} a ${tienda.cuantos(mas)} (de ${euros(tienda.minimo(menos))} a ${euros(tienda.minimo(mas))})`;
};
const PAIS = new Intl.DisplayNames('es', { type: 'region' });
Object.assign(PRECIOS, {
  PAISES: tienda.PAISES.map((p) => [PAIS.of(p), p]).sort(([a], [b]) => a.localeCompare(b, 'es')).map(([nombre, p]) => `<option value="${p}"${p === 'ES' ? ' selected' : ''}>${nombre}</option>`).join(''),
  EUROS_DRAGON: euros(tienda.minimo(ASPECTOS.find((a) => a.clave === 'dragon_espada').cupones)),
  DE_INSTRUMENTOS: ENTRE('Instrumentos'), DE_JUGUETES: ENTRE('Juguetes'),
  LISTA: Object.entries({ Parcelas: Object.entries(tienda.PARCELAS).map(([t, n]) => [t.replace(/^./, (c) => c.toUpperCase()), n]), ...CATALOGO }).map(([grupo, l]) => `<section><h3>${grupo}</h3><dl>${[...new Set(l.map(([, n]) => n))].map((n) => `<div><dt>${tienda.cuantos(n)}<span>${euros(tienda.minimo(n))}</span></dt><dd>${l.filter(([, x]) => x === n).map(([nombre]) => escapar(nombre)).join(', ')}</dd></div>`).join('')}</dl></section>`).join('\n'),
});
/** Cuántas parcelas de ese tamaño puede conseguir quien compra; sin el dato, nada. */
const QUEDAN = (n) => (n === undefined ? '' : `<span class="quedan">${n < 0 ? 'Ya tienes una' : n === 0 ? 'Ahora no queda ninguna libre' : n === 1 ? 'Queda 1 libre' : `Quedan ${n} libres`}</span>`);
const GRANDES = (n, quedan) => {
  const [parcela, dice] = tienda.grandes(n, quedan);
  return `${parcela ? `<img class="parcela" src="/img/parcela-${parcela}.webp" alt="" width="640" height="560" loading="lazy" decoding="async">` : `<span class="minis">${tienda.EJEMPLOS[24].map((k) => `<img src="${foto(k)}" alt="" width="360" height="360" loading="lazy" decoding="async">`).join('')}</span>`}<span>${dice}</span>`;
};
const DATOS = cupones && { ...Object.fromEntries(Object.entries(cupones.titular).map(([k, v]) => [k, v ? escapar(v) : '<i>(pendiente de indicar)</i>'])), CORREO: CORREO(cupones.titular.TITULAR_CORREO) };
const condiciones = cupones && comprimir(TIPOS['.html'], rellenar(plantillaCondiciones, { borrador: !cupones.real }, { ...DATOS, ...PRECIOS, WEB: escapar(new URL(WEB).host), DISCORD: escapar(DISCORD) }));

/** @param que «compra», «entrada», «gracias», «espera», «desistir» o «desistido»; @param aviso lo que ha fallado, si ha fallado algo */
function paginaCupones(req, res, que, { jugador, enlace = '', historial = [], compra, llegan = 0, aviso = '', codigo = 200 } = {}) {
  const partes = {
    [que]: true, escaparate: que === 'compra' || que === 'entrada', aviso: Boolean(aviso), prueba: !cupones.real, saldo: jugador?.tiene > 0, debe: jugador?.tiene < 0, historial: historial.length > 0,
  };
  const compras = historial.map((c) => `<li><b>${tienda.cuantos(c.cupones)}</b><span>${FECHA.format(c.cuando)}</span><span>${euros(c.importe)}${c.devuelto >= c.importe ? ', devueltos' : c.devuelto ? `, devueltos ${euros(c.devuelto)}` : ''}</span>${c.desistir ? `<form method="post" action="/cupones/desistir"><input type="hidden" name="j" value="${escapar(enlace)}"><input type="hidden" name="pago" value="${escapar(c.pago)}"><button>Desistir del contrato aquí</button></form>` : ''}</li>`);
  const html = rellenar(plantillaCupones, partes, {
    ...DATOS, ...PRECIOS, DISCORD: escapar(DISCORD), JUGADOR: escapar(jugador?.nombre || ''), TIENE: tienda.cuantos(Math.abs(jugador?.tiene || 0)), ENLACE: escapar(enlace), AVISO: escapar(aviso), LLEGAN: tienda.cuantos(llegan), HISTORIAL: compras.join('\n'), EXPOSITOR,
    GRANDES_80: GRANDES(80, jugador?.parcelas), GRANDES_130: GRANDES(130, jugador?.parcelas), QUEDAN_MEDIANA: QUEDAN(jugador?.parcelas?.mediana), QUEDAN_GRANDE: QUEDAN(jugador?.parcelas?.grande),
    PAGO: escapar(compra?.pago || ''), COMPRA: tienda.cuantos(compra?.cupones || 0), FECHA: FECHA.format(compra?.cuando || 0), IMPORTE: euros(compra?.importe || 0), SIN_USAR: tienda.cuantos(compra?.sinUsar || 0), DEVUELVE: euros(compra?.desistir || 0), AHORA: HORA.format(Date.now()),
  });
  enviar(req, res, codigo, { 'Content-Type': TIPOS['.html'], ...PAGO }, html);
}

/** El cuerpo de la petición, o null si pesa demasiado. */
async function leer(req, tope) {
  const trozos = [];
  let peso = 0;
  for await (const t of req) {
    peso += t.length;
    if (peso > tope) return null;
    trozos.push(t);
  }
  return Buffer.concat(trozos);
}

async function atenderCupones(req, res, url) {
  const ver = req.method === 'GET' || req.method === 'HEAD';
  const pide = new URL(req.url, 'http://web').searchParams;
  const CADUCADO = 'Este enlace ha caducado. Abre otra vez la compra desde el juego.';
  if (ver && (url === '/cupones' || url === '/cupones/gracias')) {
    const enlace = pide.get('j') || '';
    const jugador = enlace && cupones.leerEnlace(enlace);
    if (url === '/cupones/gracias' && jugador) {
      const llegan = await cupones.confirmar(jugador, pide.get('s')).catch((e) => (console.warn('Cupones:', e.message), 0));
      return paginaCupones(req, res, llegan ? 'gracias' : 'espera', { jugador, llegan });
    }
    if (!jugador || jugador.caducado) return paginaCupones(req, res, 'entrada', { aviso: enlace ? CADUCADO : '' });
    const historial = await cupones.historial(jugador).catch((e) => (console.warn('Cupones:', e.message), []));
    return paginaCupones(req, res, 'compra', { jugador, enlace, historial });
  }
  if (ver && url === '/cupones/condiciones') return enviarTexto(req, res, condiciones, 'no-cache');
  if (req.method !== 'POST') return ver ? noEsta(req, res) : enviar(req, res, 405, { Allow: 'GET, HEAD, POST' }, '');
  const cuerpo = await leer(req, url === '/cupones/aviso' ? 1 << 20 : 1 << 17);
  if (!cuerpo) return enviar(req, res, 413, { Connection: 'close' }, '');
  if (url === '/cupones/aviso') return enviar(req, res, cupones.recibir(req.headers['stripe-signature'], cuerpo), {}, '');
  if (url === '/cupones/juego') {
    const respuesta = await cupones.contestar(req.headers['x-calvos-firma'], cuerpo).catch(() => null);
    return respuesta ? enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-store' }, JSON.stringify(respuesta)) : enviar(req, res, 403, {}, '');
  }
  const datos = new URLSearchParams(cuerpo.toString());
  if (url === '/cupones/codigo') {
    const enlace = cupones.canjearCodigo(datos.get('codigo'));
    return enlace ? enviar(req, res, 303, { Location: `/cupones?j=${enlace}`, ...PAGO }, '') : paginaCupones(req, res, 'entrada', { aviso: 'Ese código no vale o ha caducado. Pide otro en el juego.', codigo: 400 });
  }
  if (url === '/cupones/pagar') {
    const enlace = datos.get('j') || '', jugador = cupones.leerEnlace(enlace);
    if (!jugador || jugador.caducado) return paginaCupones(req, res, 'entrada', { aviso: CADUCADO, codigo: 400 });
    if (datos.get('acepto') !== 'si' || datos.get('mayor') !== 'si') return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Marca las dos casillas para poder continuar.', codigo: 400 });
    if (!datos.get('cupones')) return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Elige cuántos cupones quieres.', codigo: 400 });
    const cuantos = Number(datos.get(datos.get('cupones') === 'sueltos' ? 'sueltos' : 'cupones'));
    if (!tienda.precio(cuantos)) return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: `Sueltos se venden de 1 a ${tienda.SUELTOS} cupones. Para más, elige un paquete.`, codigo: 400 });
    const pais = datos.get('pais');
    if (!tienda.PAISES.includes(pais)) return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Por ahora, los cupones solo se venden a residentes en la Unión Europea.', codigo: 400 });
    try {
      const destino = await cupones.pagar(jugador, enlace, cuantos, pais);
      if (destino) return enviar(req, res, 303, { Location: destino, ...PAGO }, '');
      return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Has abierto muchas compras seguidas. Espera diez minutos y vuelve a intentarlo.', codigo: 429 });
    } catch (e) {
      console.warn('Cupones:', e.message);
      return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Ahora mismo no se puede pagar. No se te ha cobrado nada: inténtalo dentro de unos minutos.', codigo: 502 });
    }
  }
  if (url === '/cupones/desistir') {
    const enlace = datos.get('j') || '', jugador = cupones.leerEnlace(enlace), pago = datos.get('pago');
    if (!jugador || jugador.caducado) return paginaCupones(req, res, 'entrada', { aviso: CADUCADO, codigo: 400 });
    try {
      const confirma = datos.get('confirmo') === 'si';
      const compra = confirma ? await cupones.desistir(jugador, pago) : (await cupones.historial(jugador)).find((c) => c.pago === pago && c.desistir);
      if (compra) return paginaCupones(req, res, confirma ? 'desistido' : 'desistir', { jugador, enlace, compra });
      return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Esa compra ya no admite el desistimiento: ha pasado el plazo, se han usado los cupones o ya se ha devuelto.', codigo: 400 });
    } catch (e) {
      console.warn('Cupones:', e.message);
      return paginaCupones(req, res, 'compra', { jugador, enlace, aviso: 'Ahora mismo no se puede tramitar la devolución. Inténtalo dentro de unos minutos o escríbenos.', codigo: 502 });
    }
  }
  noEsta(req, res);
}

const servidor = http.createServer(async (req, res) => {
  const deCupones = cupones && /^\/cupones(?:\/(?:gracias|aviso|juego|codigo|pagar|condiciones|desistir))?(?:\?|$)/.test(req.url);
  if (deCupones) {
    return atenderCupones(req, res, req.url.split('?')[0]).catch((e) => {
      console.warn('Cupones:', e.message);
      if (!res.headersSent) enviar(req, res, 500, {}, '');
    });
  }
  if (req.method !== 'GET' && req.method !== 'HEAD') return enviar(req, res, 405, { Allow: 'GET, HEAD' }, '');
  let url;
  try {
    url = decodeURIComponent(req.url.split('?')[0]);
  } catch {
    return noEsta(req, res);
  }
  if (url === '/') return enviarTexto(req, res, portada(), 'no-cache');
  if (url === '/ayuda') return enviarTexto(req, res, ayuda, 'no-cache');
  if (url === '/creditos') return enviarTexto(req, res, creditos, 'no-cache');
  if (url === '/salud') return enviar(req, res, 200, { 'Content-Type': TIPOS['.txt'] }, 'bien');
  if (url === '/api/estado') {
    return enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-store' }, JSON.stringify(await estado()));
  }
  if (url === '/api/descargas.json' && anuncio) {
    return enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-cache' }, JSON.stringify(anuncio));
  }
  if (url === '/api/launcher/manifest.json' && paquete) {
    return enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-cache' }, manifiesto());
  }
  const archivo = archivos.get(url);
  if (archivo) {
    // Las direcciones de siempre siguen valiendo. «?origen=web» es para quien copia los archivos a GitHub.
    const enGitHub = url.startsWith('/descargas/') && !/[?&]origen=web(&|$)/.test(req.url) && github.modpack(url.slice(11));
    if (enGitHub) return enviar(req, res, 302, { Location: enGitHub, 'Cache-Control': 'no-cache' }, '');
    const cache = req.url.includes('?v=') ? 'public, max-age=31536000, immutable' : 'public, max-age=300';
    return archivo.cuerpo ? enviarTexto(req, res, archivo, cache) : enviarArchivo(req, res, archivo, cache);
  }
  if (url.startsWith('/fotos/') && listaFotos.includes(url.slice(7))) {
    return enviarArchivo(req, res, { ruta: path.join(FOTOS, url.slice(7)), tipo: TIPOS[path.extname(url).toLowerCase()] }, 'public, max-age=3600');
  }
  noEsta(req, res);
});

servidor.listen(PUERTO, () => {
  console.log(`Web de CalvosCraft en el puerto ${PUERTO}`);
  estado(); // así la primera visita ya lo encuentra sabido
  github.mirar();
  setInterval(github.mirar, Number(process.env.GITHUB_CADA) || 5 * 60_000).unref();
});
for (const s of ['SIGTERM', 'SIGINT']) {
  process.on(s, () => {
    servidor.close(() => process.exit(0));
    servidor.closeIdleConnections();
    setTimeout(() => process.exit(0), 3000).unref();
  });
}
