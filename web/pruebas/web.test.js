'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const http = require('node:http');
const net = require('node:net');
const os = require('node:os');
const path = require('node:path');
const { candidatas, crearEstado, puertasDeEnlace } = require('../estado');
const { crear } = require('./servidor_falso');

// Los comandos que ve cada jugador
const RUTA_ORDENES = path.join(__dirname, '../../mod/src/main/java/gg/calvos/craft/juego/Ordenes.java');
const ORDENES = fs.existsSync(RUTA_ORDENES) && fs.readFileSync(RUTA_ORDENES, 'utf8');
// Cada fiesta del año tiene el suyo
const RUTA_FIESTAS = path.join(__dirname, '../../mod/src/main/resources/calvoscraft/fiestas.json');
const FIESTAS = fs.existsSync(RUTA_FIESTAS) ? JSON.parse(fs.readFileSync(RUTA_FIESTAS, 'utf8')).fiestas.map((f) => f.clave) : [];

const escuchar = (s) => new Promise((bien) => s.listen(0, '127.0.0.1', () => bien(s.address().port)));

const parado = (s) => new Promise((bien) => s.close(bien));

test('estado: servidor encendido, también si la respuesta llega a trozos', async () => {
  for (const trozos of [false, true]) {
    const s = crear(4, 10, trozos);
    const puerto = await escuchar(s);
    assert.deepEqual(await crearEstado([`127.0.0.1:${puerto}`])(), { enLinea: true, jugadores: 4, maximo: 10 });
    s.close();
  }
});

test('estado: dice qué versión y qué novedades lleva el juego, y solo si tienen la forma esperada', async () => {
  const version = '0b43885b-9af3a1c2/1f2e3d4c';
  for (const [insertion, dice] of [[version, { version }], [`${version} aspectos-armas`, { version, novedades: 'aspectos-armas' }], [`${version} `, { version }], ['<b>no</b>', {}]]) {
    const s = crear(4, 10, false, { text: 'CalvosCraft', insertion });
    try {
      assert.deepEqual(await crearEstado([`127.0.0.1:${await escuchar(s)}`])(), { enLinea: true, jugadores: 4, maximo: 10, ...dice });
    } finally {
      s.close();
    }
  }
});

test('estado: si nadie contesta bien no se sabe, y no se dice apagado', async () => {
  const mudo = net.createServer(() => {});
  const basura = net.createServer((s) => { s.on('error', () => {}); s.end(Buffer.from([5, 0, 3, 123, 123, 123])); });
  const enorme = net.createServer((s) => { s.on('error', () => {}); s.write(Buffer.from([255, 255, 255, 255, 7])); });
  for (const s of [mudo, basura, enorme]) {
    const estado = crearEstado([`127.0.0.1:${await escuchar(s)}`, '127.0.0.1:1', 'no.existe.invalid:25565'], { espera: 200, cache: 0 });
    for (let i = 0; i < 3; i++) assert.deepEqual(await estado(), { enLinea: null });
    s.close();
  }
});

test('estado: manda el orden de la lista, y si deja de contestar se busca otra', async () => {
  const [primera, segunda] = [crear(1), crear(2)];
  const mudo = net.createServer(() => {});
  const lista = [mudo, primera, segunda];
  const estado = crearEstado(await Promise.all(lista.map(async (s) => `127.0.0.1:${await escuchar(s)}`)), { espera: 200, cache: 0 });
  assert.equal((await estado()).jugadores, 1);
  await parado(primera);
  assert.equal((await estado()).jugadores, 2);
  await parado(segunda);
  assert.equal((await estado()).enLinea, true, 'un fallo suelto no cuenta');
  assert.equal((await estado()).enLinea, false);
  mudo.close();
});

test('estado: puertas de enlace del contenedor y lista sin repetir', () => {
  const rutas = path.join(os.tmpdir(), `rutas-${process.pid}`);
  fs.writeFileSync(rutas, 'Iface\tDestination\tGateway\neth0\t00000000\t010012AC\t0003\neth0\t000012AC\t00000000\t0001\n');
  const red = (address, netmask, internal = false) => [{ family: 'IPv4', address, netmask, internal }];
  assert.deepEqual(puertasDeEnlace(rutas, { lo: red('127.0.0.1', '255.0.0.0', true), eth0: red('172.18.0.5', '255.255.0.0'), eth1: red('10.0.9.7', '255.255.255.0') }), ['172.18.0.1', '10.0.9.1']);
  fs.rmSync(rutas);
  assert.deepEqual(candidatas('juego.es', 'dentro:1').slice(0, 2), ['dentro:1', 'juego.es']);
  assert.equal(candidatas('juego.es')[0], 'juego.es');
  assert.ok(candidatas('juego.es').includes('calvoscraft.railway.internal:25565'));
});

test('estado: muchas visitas a la vez son una sola pregunta', async () => {
  let preguntas = 0;
  const s = crear();
  s.on('connection', () => preguntas++);
  const estado = crearEstado([`127.0.0.1:${await escuchar(s)}`]);
  await Promise.all(Array.from({ length: 50 }, estado));
  await estado();
  assert.equal(preguntas, 1);
  s.close();
});

const PUERTO = 18080 + (process.pid % 1000);
const url = `http://127.0.0.1:${PUERTO}`;
let web, descargas;

// GitHub de mentira: sin versión del modpack hasta que se publica
const VERSIONES = '/NkrowOne/CalvosCraft-Launcher/releases';
let publicado = null;
let fallo = false;
let base;
const falso = http.createServer((req, res) => {
  const a = (n) => ({ name: n, size: 41e6, browser_download_url: `${base}/download/v2.3.4/${n}` });
  const cuerpo = req.url === '/api'
    ? { tag_name: 'v2.3.4', assets: [a('CalvosCraft.Launcher_2.3.4_x64-setup.exe'), { ...a('CalvosCraft.Launcher_2.3.4_aarch64.dmg'), browser_download_url: 'https://otra.es/malo.dmg' }] }
    : publicado && req.url === `${VERSIONES}/download/${publicado.etiqueta}/publicado.json` && publicado;
  res.writeHead(fallo ? 500 : cuerpo ? 200 : 404);
  res.end(JSON.stringify(cuerpo));
});
const direccion = async (archivo) => (await fetch(`${url}/descargas/${archivo}`, { redirect: 'manual' })).headers.get('location');
const hasta = async (que) => {
  for (let i = 0; i < 100; i++) {
    if (await que()) return;
    await new Promise((bien) => setTimeout(bien, 30));
  }
  assert.fail('no ha llegado a tiempo');
};

before(async () => {
  descargas = fs.mkdtempSync(path.join(os.tmpdir(), 'calvos-'));
  const pon = (n, t) => fs.writeFileSync(path.join(descargas, n), t);
  pon('datos.json', JSON.stringify({ minecraft: '26.3', fabric_loader: '0.20.1', version: '9', paquete: 'P-9.mrpack', sha512: 'def', codigo: 'aa-bb', mods: 1, megas: 7, instalador: 'I.exe', zip: 'C.zip', zip_megas: 9, instalador_megas: 8, instalador_sha256: 'abc' }));
  pon('P-9.mrpack', 'zip');
  pon('I.exe', 'MZ');
  pon('C.zip', 'PK');
  pon('instalador.json', '{"formato":1}');
  const puerto = await escuchar(falso);
  base = `http://127.0.0.1:${puerto}${VERSIONES}`;
  web = spawn(process.execPath, [path.join(__dirname, '../servidor.js')], {
    env: { ...process.env, PORT: PUERTO, DESCARGAS: descargas, MC_DIRECCION: '127.0.0.1:1', BEDROCK_DIRECCION: '', WEB_URL: 'web.es/', GITHUB_VERSIONES: base, GITHUB_API: `http://127.0.0.1:${puerto}/api`, GITHUB_CADA: 50 },
  });
  await new Promise((bien) => web.stdout.once('data', bien));
});
after(() => { web.kill(); falso.close(); falso.closeAllConnections(); fs.rmSync(descargas, { recursive: true }); });

/** Todo lo que pide una página existe, y sus imágenes llevan la huella que permite guardarlas en el navegador. */
async function recursos(html) {
  for (const [, valor] of html.matchAll(/(?:src|href|srcset)="(\/[^"#]+)"/g)) {
    for (const ruta of valor.split(', ').map((v) => v.split(' ')[0])) {
      assert.equal((await fetch(url + ruta)).status, 200, ruta);
      assert.ok(!ruta.startsWith('/img/') || ruta.includes('?v='), 'sin huella: ' + ruta);
    }
  }
}

test('página: completa, sin huecos por rellenar y con Bedrock oculto', async () => {
  const r = await fetch(url);
  const html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(!/\{\{|<!--si:|undefined/.test(html));
  assert.ok(!html.includes('Bedrock'));
  assert.ok(html.includes('/descargas/P-9.mrpack'));
  assert.ok(html.includes('/descargas/I.exe') && html.includes('/descargas/C.zip'));
  assert.ok(html.includes('no lleva firma digital') && !html.includes('aunque esté firmado'));
  assert.ok(html.includes('prismlauncher://import?url=https%3A%2F%2Fweb.es%2Fdescargas%2FP-9.mrpack'));
  assert.ok(html.includes('id="estado" role="status" hidden'), 'el estado no se enseña hasta saberlo');
  assert.ok(html.includes('Windows protegió su PC') && html.includes('Ejecutar de todas formas'), 'el aviso de Windows se explica con su ventana');
  assert.equal(html.split('Alojado por').length, 2, 'el crédito va una sola vez');
  const fotos = [...html.matchAll(/<img src="(\/fotos\/[^"]+)"/g)].map((f) => decodeURIComponent(f[1]));
  assert.equal(new Set(fotos).size, fotos.length, 'ninguna foto sale dos veces');
  assert.equal(fotos.length, fs.readdirSync(path.join(__dirname, '../publico/fotos')).filter((f) => f.endsWith('.webp')).length, 'y salen todas');
  await recursos(html);
  assert.equal((await fetch(url + '/favicon.ico')).headers.get('content-type'), 'image/x-icon');
});

test('vídeo del launcher: con huella y por trozos, como lo pide Safari', async () => {
  const html = await (await fetch(url)).text();
  const videos = [...html.matchAll(/data-video(?:-movil)?="([^"]+)"/g)].map((v) => v[1]);
  assert.equal(videos.length, 2);
  for (const v of videos) {
    assert.ok(v.includes('?v='), v);
    const pide = (Range) => fetch(url + v, { headers: { Range } });
    const primero = await pide('bytes=0-1');
    assert.equal(primero.status, 206);
    assert.equal(primero.headers.get('content-type'), 'video/mp4');
    const total = Number(primero.headers.get('content-range').split('/')[1]);
    assert.equal(primero.headers.get('content-range'), `bytes 0-1/${total}`);
    assert.equal((await primero.arrayBuffer()).byteLength, 2);
    assert.equal((await (await pide('bytes=-5')).arrayBuffer()).byteLength, 5);
    assert.equal((await (await pide(`bytes=${total - 3}-`)).arrayBuffer()).byteLength, 3);
    assert.equal((await pide(`bytes=${total}-`)).status, 416);
    assert.equal((await fetch(url + v)).status, 200);
  }
});

test('guía: completa, con sus recursos y enlaces a capítulos que existen', async () => {
  const r = await fetch(url + '/ayuda');
  const html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(!/\{\{|<!--si:|undefined/.test(html));
  assert.ok(!html.includes('data-edicion'), 'sin Bedrock no se ofrece elegir edición');
  await recursos(html);
  const capitulos = [...html.matchAll(/<article class="capitulo[^"]*" id="([^"]+)" data-grupo="[^"]+"/g)].map((c) => c[1]);
  assert.equal(capitulos.length, html.split('<article').length - 1);
  const portada = await (await fetch(url)).text();
  for (const [, id] of [...portada.matchAll(/href="\/ayuda#([^"]+)"/g), ...html.matchAll(/href="#([^"]+)"/g)]) assert.ok(html.includes(` id="${id}"`), id);
  for (const [, id] of html.matchAll(/href="\/#([^"]+)"/g)) assert.ok(portada.includes(` id="${id}"`), id);
});

test('guía: los comandos que explica son los que tienen los jugadores', { skip: !ORDENES && 'el juego aún no limita los comandos' }, async () => {
  const lista = ORDENES.match(/String nombre : new String\[\] \{([\s\S]*?)\}/)[1];
  const visibles = new Set([...lista.matchAll(/"([^"]+)"/g), ...ORDENES.matchAll(/VISIBLES\.put\("([^"]+)"/g)].map((m) => m[1]).concat(FIESTAS));
  const html = await (await fetch(url + '/ayuda')).text();
  for (const [, comando] of html.matchAll(/(?:data-copiar="|<code>)\/([\p{L}\d]+)/gu)) assert.ok(visibles.has(comando), '/' + comando);
});

test('créditos: están todos los mods, con su autor y su página, y se llega desde la portada y la guía', async () => {
  const r = await fetch(url + '/creditos');
  const html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(!/\{\{|<!--si:|undefined/.test(html));
  await recursos(html);
  const { mods } = JSON.parse(fs.readFileSync(path.join(__dirname, '../../mods/mods.lock.json'), 'utf8'));
  const { MODPACK, SERVIDOR } = require('../creditos');
  const deAqui = (lista) => lista.map((m) => m[0]).sort();
  assert.deepEqual(deAqui(MODPACK), mods.filter((m) => m.lado !== 'servidor').map((m) => m.slug).sort());
  assert.deepEqual(deAqui(SERVIDOR), mods.filter((m) => m.lado === 'servidor').map((m) => m.slug).sort());
  for (const m of mods) assert.ok(html.includes(`href="https://modrinth.com/mod/${m.slug}"`), m.slug);
  for (const pagina of ['/', '/ayuda']) assert.ok((await (await fetch(url + pagina)).text()).includes('href="/creditos"'), pagina);
});

test('descargas: el programa y el paquete se guardan, y el instalador puede leer su receta', async () => {
  for (const [archivo, dentro] of [['P-9.mrpack', 'zip'], ['I.exe', 'MZ'], ['C.zip', 'PK']]) {
    const r = await fetch(url + '/descargas/' + archivo);
    assert.match(r.headers.get('content-disposition'), /attachment/);
    assert.equal(await r.text(), dentro);
  }
  assert.equal((await (await fetch(url + '/descargas/instalador.json')).json()).formato, 1);
});

test('launcher: el manifiesto dice qué instalar, de dónde y cómo comprobarlo', async () => {
  const r = await fetch(url + '/api/launcher/manifest.json', { headers: { 'X-Forwarded-Host': 'otra.es' } });
  assert.deepEqual(await r.json(), {
    version: '9', minecraft: '26.3', fabric_loader: '0.20.1', mrpack_url: 'https://web.es/descargas/P-9.mrpack', mrpack_sha512: 'def', codigo: 'aa-bb', mods_count: 1, size_mb: 7,
  });
});

test('launcher: cada sistema descarga la última versión, y si falta su archivo va a la página de versiones', async () => {
  await hasta(async () => (await (await fetch(url)).text()).includes('Versión 2.3.4'));
  const html = await (await fetch(url)).text();
  assert.ok(html.includes(`href="${base}/download/v2.3.4/CalvosCraft.Launcher_2.3.4_x64-setup.exe"`) && html.includes('41 MB. Versión 2.3.4'));
  assert.ok(!html.includes('otra.es'), 'solo valen archivos de su repositorio');
  assert.equal(html.split(`href="${base}/latest"`).length, 3, 'Mac y Linux');
});

test('GitHub: enlaces directos al publicarse, los antiguos siguen valiendo y sin GitHub sirve la web', async () => {
  const lista = await (await fetch(url + '/api/descargas.json')).json();
  assert.match(lista.etiqueta, /^modpack-9-[0-9a-f]{8}$/);
  assert.deepEqual(lista.archivos.map((a) => a.nombre).sort(), ['C.zip', 'I.exe', 'P-9.mrpack']);
  assert.equal(await direccion('P-9.mrpack'), null);

  publicado = lista;
  const enGitHub = `${base}/download/${lista.etiqueta}/P-9.mrpack`;
  await hasta(async () => await direccion('P-9.mrpack') === enGitHub);
  assert.equal(await direccion('instalador.json'), null, 'la receta la da siempre la web');
  assert.equal(await (await fetch(url + '/descargas/P-9.mrpack?origen=web')).text(), 'zip');
  assert.equal((await (await fetch(url + '/api/launcher/manifest.json')).json()).mrpack_url, enGitHub);
  const html = await (await fetch(url)).text();
  assert.ok(!html.includes('"/descargas/') && html.includes(`import?url=${encodeURIComponent(enGitHub)}`));

  fallo = true;
  await new Promise((bien) => setTimeout(bien, 200));
  assert.equal(await direccion('P-9.mrpack'), enGitHub, 'un fallo pasajero no cambia nada');
  fallo = false;
  publicado = null;
  await hasta(async () => await direccion('P-9.mrpack') === null);
});

test('no se puede leer nada fuera de lo publicado', async () => {
  const pedir = (ruta) => new Promise((bien, mal) => {
    require('node:http').get({ port: PUERTO, host: '127.0.0.1', path: ruta }, (r) => { r.resume(); bien(r.statusCode); }).on('error', mal);
  });
  for (const ruta of ['/../servidor.js', '/%2e%2e/servidor.js', '/fotos/..%2findex.html', '/fotos/LEEME.txt', '/descargas/datos.json', '/index.html', '/ayuda.html', '/%', '/.git']) assert.equal(await pedir(ruta), 404, ruta);
});
