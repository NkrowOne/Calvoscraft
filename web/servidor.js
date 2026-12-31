'use strict';
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const crypto = require('node:crypto');
const { candidatas, crearEstado } = require('./estado');
const autores = require('./creditos');
const { anunciar, crearGitHub } = require('./github');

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
  if (/\.(css|js)$/.test(url)) archivos.set(url, comprimir(a.tipo, conHuella(fs.readFileSync(a.ruta, 'utf8'))));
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
  codigo: paquete.codigo, // el mismo con el que empieza «version» en /api/estado cuando el juego y el modpack ya son de la misma actualización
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
  const partes = { mac, 'sin-mac': !mac, huella: Boolean(windows.sha256), bedrock: Boolean(bedrock), fotos: fotos.length > 0, descargas: Boolean(paquete), 'sin-descargas': !paquete, firmado: Boolean(paquete?.instalador_firmado), 'sin-firma': !paquete?.instalador_firmado };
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
    FOTOS: galeria(fotos),
  };
  // Un nombre tan largo solo se parte por sus separaciones, nunca por mitad de una palabra
  valores.LAUNCHER_ARCHIVO_PARTIDO = valores.LAUNCHER_ARCHIVO.replace(/[_-]|\.(?=[A-Z])/g, '$&<wbr>');
  const elegir = (texto) => texto.replace(/<!--si:([\w-]+)-->([\s\S]*?)<!--fin:\1-->/g, (_, parte, dentro) => (partes[parte] ? elegir(dentro) : ''));
  let html = elegir(base);
  html = html.replace(/\{\{(\w+)\}\}/g, (_, clave) => valores[clave]);
  return comprimir(TIPOS['.html'], conHuella(html));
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

const servidor = http.createServer(async (req, res) => {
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
