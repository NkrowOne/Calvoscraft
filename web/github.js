'use strict';
// Las descargas se sirven desde las versiones publicadas en el repositorio de CalvosCraft Launcher.
//
// - Modpack: esta web anuncia sus archivos en /api/descargas.json. Una acción de aquel repositorio los copia en una
//   versión cuya etiqueta sale de su contenido, y al final añade «publicado.json». Mientras no esté, o si deja de
//   estar, los sirve esta web: así ningún despliegue se queda sin descargas ni ofrece las de otra versión.
// - Launcher: los archivos de su última versión publicada.
const crypto = require('node:crypto');

const sha256 = (datos) => crypto.createHash('sha256').update(datos).digest('hex');

/** `archivos`: [{ nombre, datos }] */
function anunciar(version, archivos) {
  const lista = archivos.map(({ nombre, datos }) => ({ nombre, sha256: sha256(datos), tamano: datos.length }));
  const clave = sha256(JSON.stringify(lista)).slice(0, 8);
  return { etiqueta: `modpack-${version}-${clave}`, archivos: lista };
}

const SISTEMAS = { windows: /_x64-setup\.exe$/, mac: /_aarch64\.dmg$/, linux: /_amd64\.AppImage$/ };

function crearGitHub({ versiones, api, anuncio, alCambiar, espera = 10_000 }) {
  let publicado = false;
  let launcher = null;

  const pedir = (url) => fetch(url, { headers: { 'User-Agent': 'CalvosCraft-web' }, signal: AbortSignal.timeout(espera) });

  async function mirarModpack() {
    if (!anuncio) return;
    const r = await pedir(`${versiones}/download/${anuncio.etiqueta}/publicado.json`);
    // Con cualquier otro fallo no se sabe: se queda como estaba
    if (r.status === 404) publicado = false;
    else if (r.ok) publicado = (await r.json()).etiqueta === anuncio.etiqueta;
  }

  async function mirarLauncher() {
    const r = await pedir(api);
    if (!r.ok) return;
    const { tag_name: etiqueta, assets } = await r.json();
    if (!/^v\d+\.\d+\.\d+$/.test(etiqueta)) return;
    const nuevo = { version: etiqueta.slice(1) };
    for (const [sistema, nombre] of Object.entries(SISTEMAS)) {
      const a = assets.find((x) => nombre.test(x.name) && x.browser_download_url.startsWith(`${versiones}/download/`));
      if (a) nuevo[sistema] = { url: a.browser_download_url, megas: Math.round(a.size / 1e6), sha256: /^sha256:([0-9a-f]{64})$/.exec(a.digest)?.[1] };
    }
    launcher = nuevo;
  }

  async function mirar() {
    const antes = JSON.stringify([publicado, launcher]);
    await Promise.allSettled([mirarModpack(), mirarLauncher()]);
    if (JSON.stringify([publicado, launcher]) !== antes) alCambiar();
  }

  return {
    mirar,
    /** Dirección en GitHub de un archivo del modpack, o null si lo tiene que servir la web. */
    modpack: (nombre) => (publicado && anuncio.archivos.some((a) => a.nombre === nombre) ? `${versiones}/download/${anuncio.etiqueta}/${encodeURIComponent(nombre)}` : null),
    /** Descarga del launcher para un sistema. Si no se sabe, la página de la última versión. */
    launcher: (sistema) => launcher?.[sistema] || { url: `${versiones}/latest`, megas: null },
    version: () => launcher?.version || null,
  };
}

module.exports = { anunciar, crearGitHub };
