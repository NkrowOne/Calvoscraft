'use strict';
// Dibuja en 3D las imágenes de la página de cupones y las deja en publico/img. Necesita Playwright, Pillow y three:
//
//     npm install --prefix /tmp/tres three@0.188
//     TRES=/tmp/tres/node_modules/three node web/portada/cupones/dibujar.js
const { chromium } = require('playwright');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs'), http = require('node:http'), os = require('node:os'), path = require('node:path');

const RAIZ = path.resolve(__dirname, '../../..');
const CARPETAS = { juego: path.join(RAIZ, 'mod/src/main/resources/assets/calvoscraft'), letras: path.join(RAIZ, 'web/publico/letras'), tres: process.env.TRES || '/tmp/tres/node_modules/three', dibujo: __dirname };
const TIPOS = { '.js': 'text/javascript', '.json': 'application/json', '.png': 'image/png', '.woff2': 'font/woff2' };
const PAGINA = `<!doctype html><meta charset=utf-8><style>body{margin:0;background:transparent}</style>
<script type="importmap">{"imports":{"three":"/tres/build/three.module.js","three/addons/":"/tres/examples/jsm/"}}</script>
<script type="module">
import * as L from '/dibujo/lib.js'; import * as E from '/dibujo/escenas.js';
try { const q = new URLSearchParams(location.search); await E[q.get('e')](L, q); document.title = 'listo'; } catch (e) { console.error(e.stack); document.title = 'mal'; }
</script>`;

const JUEGOS = ['bosque', 'runas', 'reloj', 'cuervo', 'sol', 'dragon', 'segador'];
/** nombre, escena, ancho, alto y lo que pide la escena */
const IMAGENES = [
  ['cupon', 'p1', 760, 560], ['cupones-5', 'p5', 760, 560], ['cupones-11', 'p11', 760, 560], ['cupones-24', 'p24', 760, 560], ['cupones-80', 'p80', 760, 560], ['cupones-130', 'p130', 1100, 700],
  ['parcela-mediana', 'parcela', 520, 460, { k: 'mediana:0:.1:.134' }], ['parcela-grande', 'parcela', 640, 560, { k: 'grande:0:.12:.095' }], 
  ...['fondo', 'armas', 'delante'].map((capa) => [`cupones-portada-${capa}`, 'portada', 1500, 1100, { capa }]),
  ...JUEGOS.flatMap((j) => ['espada', 'pico'].map((t) => [`aspecto-${j}-${t}`, 'sola', 360, 360, { k: `${j}_${t}`, t: 2.05 }])),
  ['cupones-instrumentos', 'fila', 1400, 520, { paso: 1.2, k: 'electrica:1.95:-.3,saxofon:1.6,acordeon:1.4,violin:1.75,trompeta:1.6' }],
  ['cupones-juguetes', 'fila', 1400, 520, { paso: 1.2, k: 'pompero:1.8:.2,dado:1.0,bola_cristal:1.3,pollo_goma:1.7,confeti:1.8:-.3' }],
  ['cupones-armeria', 'fila', 1400, 520, { paso: 1.2, k: 'katana:1.6:-.42,dragon:1.4:0:0:2.6,tridente:1.6:-.2,medusa:1.4:0:0:2.6,arco_curvo:1.6:.2' }],
];

(async () => {
  const servidor = http.createServer((q, r) => {
    const [, donde, ...resto] = decodeURIComponent(q.url.split('?')[0]).split('/');
    if (!donde) return r.writeHead(200, { 'Content-Type': 'text/html' }).end(PAGINA);
    fs.readFile(path.join(CARPETAS[donde] || '/nada', ...resto), (e, d) => r.writeHead(e ? 404 : 200, { 'Content-Type': TIPOS[path.extname(resto.at(-1) || '')] || '' }).end(d));
  }).listen(0);
  const pedidas = process.argv.slice(2), sale = fs.mkdtempSync(path.join(os.tmpdir(), 'cupones-'));
  const navegador = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const cola = IMAGENES.filter(([nombre]) => !pedidas.length || pedidas.includes(nombre));
  await Promise.all(Array.from({ length: 4 }, async () => {
    for (let t; (t = cola.shift());) {
      const [nombre, escena, w, h, mas] = t, p = await navegador.newPage({ viewport: { width: w, height: h } });
      p.on('console', (x) => x.type() === 'error' && console.error(nombre, x.text()));
      await p.goto(`http://localhost:${servidor.address().port}/?${new URLSearchParams({ e: escena, w, h, ...mas })}`);
      await p.waitForFunction(() => /listo|mal/.test(document.title), null, { timeout: 120_000 });
      await p.screenshot({ path: path.join(sale, nombre + '.png'), omitBackground: true });
      await p.close();
    }
  }));
  await navegador.close();
  servidor.close();
  console.log(execFileSync('python3', [path.join(__dirname, 'empaquetar.py'), sale]).toString().trim());
  fs.rmSync(sale, { recursive: true });
})();
