'use strict';
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const crypto = require('node:crypto');
const { candidatas, crearEstado } = require('./estado');

const PUBLICO = path.join(__dirname, 'publico');
const FOTOS = path.join(PUBLICO, 'fotos');
const DESCARGAS = process.env.DESCARGAS || path.join(__dirname, 'descargas');

const PUERTO = Number(process.env.PORT) || 8080;
const DIRECCION = process.env.DIRECCION || 'minecraft.calvos.gg';
// Sin «https://» no funcionan ni la descarga del launcher ni el botón de Prism: si falta en la variable, se añade.
const enlace = (d) => (/^https?:\/\//i.test(d) ? d : `https://${d}`).replace(/\/+$/, '');
const WEB = enlace((process.env.WEB_URL || '').trim() || DIRECCION);
const DISCORD = enlace((process.env.DISCORD_URL || '').trim() || 'discord.gg/Calvos');
const estado = crearEstado(candidatas(DIRECCION, process.env.MC_DIRECCION));

const TIPOS = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.txt': 'text/plain; charset=utf-8', '.json': 'application/json', '.svg': 'image/svg+xml', '.ico': 'image/x-icon', '.png': 'image/png',
  '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.webp': 'image/webp', '.woff2': 'font/woff2',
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
const conHuella = (texto) => texto.replace(/(["'(])(\/(?:img|letras|[\w-]+\.(?:css|js))[\w./-]*)(?=["')])/g, (todo, antes, url) => (huellas[url] ? `${antes}${url}?v=${huellas[url]}` : todo));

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

// Lo que lee CalvosCraft Launcher para instalar y actualizar el modpack.
const manifiesto = paquete && JSON.stringify({
  version: paquete.version,
  minecraft: paquete.minecraft,
  fabric_loader: paquete.fabric_loader,
  mrpack_url: `${WEB}/descargas/${paquete.paquete}`,
  mrpack_sha512: paquete.sha512,
  mods_count: paquete.mods,
  size_mb: paquete.megas,
});

// --- Página ------------------------------------------------------------------------------------------------
const plantilla = fs.readFileSync(path.join(PUBLICO, 'index.html'), 'utf8');
const plantillaAyuda = fs.readFileSync(path.join(PUBLICO, 'ayuda.html'), 'utf8');
const bedrock = process.env.BEDROCK_DIRECCION;

function galeria(fotos) {
  return fotos.map((f) => {
    const pie = path.parse(f).name.replace(/^\d+[\s._-]*/, '').replace(/[-_]+/g, ' ').trim();
    const texto = escapar(pie.charAt(0).toUpperCase() + pie.slice(1));
    const url = '/fotos/' + encodeURIComponent(f);
    return `<a class="foto" href="${url}"><img src="${url}" alt="${texto || 'Captura de CalvosCraft'}" loading="lazy" decoding="async">${texto ? `<span>${texto}</span>` : ''}</a>`;
  }).join('\n');
}

function componer(todas, base = plantilla) {
  // Las que ya salen en la página no se repiten en la galería.
  const fotos = todas.filter((f) => !plantilla.includes('/fotos/' + f));
  const partes = { bedrock: Boolean(bedrock), fotos: fotos.length > 0, descargas: Boolean(paquete), 'sin-descargas': !paquete, firmado: Boolean(paquete?.instalador_firmado), 'sin-firma': !paquete?.instalador_firmado };
  const valores = {
    DIRECCION: escapar(DIRECCION),
    DISCORD: escapar(DISCORD),
    VERSION: escapar(paquete?.minecraft || '26.3'),
    BEDROCK_DIRECCION: escapar(bedrock || ''),
    BEDROCK_PUERTO: escapar(process.env.BEDROCK_PUERTO || '19132'),
    PAQUETE: escapar(paquete?.paquete || ''),
    MEGAS: escapar(paquete?.megas || ''),
    ZIP: escapar(paquete?.zip || ''),
    ZIP_MEGAS: escapar(paquete?.zip_megas || ''),
    INSTALADOR: escapar(paquete?.instalador || ''),
    INSTALADOR_MEGAS: escapar(paquete?.instalador_megas || ''),
    INSTALADOR_SHA256: escapar(paquete?.instalador_sha256 || ''),
    PRISM: escapar(`prismlauncher://import?url=${encodeURIComponent(`${WEB}/descargas/${paquete?.paquete}`)}`),
    WEB: escapar(WEB),
    N_FOTOS: Math.min(fotos.length, 5),
    FOTOS: galeria(fotos),
  };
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
const ayuda = componer([], plantillaAyuda);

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
    res.writeHead(200, { ...cabeceras, 'Content-Length': info.size });
    if (req.method === 'HEAD') return res.end();
    fs.createReadStream(a.ruta).on('error', () => res.destroy()).pipe(res);
  });
}

const PERDIDO = conHuella('<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Aquí no hay nada</title><link rel="stylesheet" href="/estilo.css"></head><body class="perdido"><h1>Aquí no hay nada</h1><a class="boton oro grande" href="/">Volver a CalvosCraft</a></body></html>');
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
  if (url === '/salud') return enviar(req, res, 200, { 'Content-Type': TIPOS['.txt'] }, 'bien');
  if (url === '/api/estado') {
    return enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-store' }, JSON.stringify(await estado()));
  }
  if (url === '/api/launcher/manifest.json' && manifiesto) {
    return enviar(req, res, 200, { 'Content-Type': TIPOS['.json'], 'Cache-Control': 'no-cache' }, manifiesto);
  }
  const archivo = archivos.get(url);
  if (archivo) {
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
});
for (const s of ['SIGTERM', 'SIGINT']) {
  process.on(s, () => {
    servidor.close(() => process.exit(0));
    servidor.closeIdleConnections();
    setTimeout(() => process.exit(0), 3000).unref();
  });
}
