'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const net = require('node:net');
const os = require('node:os');
const path = require('node:path');
const { candidatas, crearEstado, puertasDeEnlace } = require('../estado');
const { crear } = require('./servidor_falso');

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
before(async () => {
  descargas = fs.mkdtempSync(path.join(os.tmpdir(), 'calvos-'));
  const pon = (n, t) => fs.writeFileSync(path.join(descargas, n), t);
  pon('datos.json', JSON.stringify({ minecraft: '26.3', fabric_loader: '0.20.1', version: '9', paquete: 'P-9.mrpack', sha512: 'def', mods: 1, megas: 7, instalador: 'I.exe', zip: 'C.zip', zip_megas: 9, instalador_megas: 8, instalador_sha256: 'abc' }));
  pon('P-9.mrpack', 'zip');
  pon('I.exe', 'MZ');
  pon('C.zip', 'PK');
  pon('instalador.json', '{"formato":1}');
  web = spawn(process.execPath, [path.join(__dirname, '../servidor.js')], {
    env: { ...process.env, PORT: PUERTO, DESCARGAS: descargas, MC_DIRECCION: '127.0.0.1:1', BEDROCK_DIRECCION: '', WEB_URL: 'web.es/' },
  });
  await new Promise((bien) => web.stdout.once('data', bien));
});
after(() => { web.kill(); fs.rmSync(descargas, { recursive: true }); });

test('página: completa, sin huecos por rellenar y con Bedrock oculto', async () => {
  const r = await fetch(url);
  const html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(!/\{\{|<!--si:|undefined/.test(html));
  assert.ok(!html.includes('Bedrock'));
  assert.ok(html.includes('/descargas/P-9.mrpack'));
  assert.ok(html.includes('/descargas/I.exe') && html.includes('/descargas/C.zip'));
  assert.ok(html.includes('pendiente de firma digital') && !html.includes('aunque esté firmado'));
  assert.ok(html.includes('prismlauncher://import?url=https%3A%2F%2Fweb.es%2Fdescargas%2FP-9.mrpack'));
  assert.ok(html.includes('id="estado" role="status" hidden'), 'el estado no se enseña hasta saberlo');
  assert.equal(html.split('Alojado por').length, 2, 'el crédito va una sola vez');
  const fotos = [...html.matchAll(/<img src="(\/fotos\/[^"]+)"/g)].map((f) => decodeURIComponent(f[1]));
  assert.equal(new Set(fotos).size, fotos.length, 'ninguna foto sale dos veces');
  assert.equal(fotos.length, fs.readdirSync(path.join(__dirname, '../publico/fotos')).filter((f) => f.endsWith('.webp')).length, 'y salen todas');
  for (const [, ruta] of html.matchAll(/(?:src|href|srcset)="(\/[^"#]+)"/g)) assert.equal((await fetch(url + ruta)).status, 200, ruta);
  assert.equal((await fetch(url + '/favicon.ico')).headers.get('content-type'), 'image/x-icon');
});

test('guía: completa, con sus recursos y enlaces a capítulos que existen', async () => {
  const r = await fetch(url + '/ayuda');
  const html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(!/\{\{|<!--si:|undefined/.test(html));
  assert.ok(!html.includes('data-edicion'), 'sin Bedrock no se ofrece elegir edición');
  for (const [, ruta] of html.matchAll(/(?:src|href)="(\/[^"#]+)"/g)) assert.equal((await fetch(url + ruta)).status, 200, ruta);
  const capitulos = [...html.matchAll(/<article class="capitulo[^"]*" id="([^"]+)" data-grupo="[^"]+"/g)].map((c) => c[1]);
  assert.equal(capitulos.length, html.split('<article').length - 1);
  const portada = await (await fetch(url)).text();
  for (const [, id] of [...portada.matchAll(/href="\/ayuda#([^"]+)"/g), ...html.matchAll(/href="#([^"]+)"/g)]) assert.ok(capitulos.includes(id) || id === 'guia', id);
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
    version: '9', minecraft: '26.3', fabric_loader: '0.20.1', mrpack_url: 'https://web.es/descargas/P-9.mrpack', mrpack_sha512: 'def', mods_count: 1, size_mb: 7,
  });
});

test('no se puede leer nada fuera de lo publicado', async () => {
  const pedir = (ruta) => new Promise((bien, mal) => {
    require('node:http').get({ port: PUERTO, host: '127.0.0.1', path: ruta }, (r) => { r.resume(); bien(r.statusCode); }).on('error', mal);
  });
  for (const ruta of ['/../servidor.js', '/%2e%2e/servidor.js', '/fotos/..%2findex.html', '/fotos/LEEME.txt', '/descargas/datos.json', '/index.html', '/ayuda.html', '/%', '/.git']) assert.equal(await pedir(ruta), 404, ruta);
});
