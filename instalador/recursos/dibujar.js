#!/usr/bin/env node
// Dibuja la cabecera y el pie de la ventana, al doble de tamaño, con las imágenes y letras de la web.
//   node instalador/recursos/dibujar.js      (necesita Playwright)
const { chromium } = require('playwright');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

const web = (r) => pathToFileURL(path.join(__dirname, '../../web/publico', r)).href;
const PAGINA = `<style>
@font-face { font-family: B; src: url(${web('letras/bricolage.woff2')}); font-weight: 200 800; }
@font-face { font-family: M; src: url(${web('letras/manrope.woff2')}); font-weight: 200 800; }
body { margin: 0; }
div { display: flex; align-items: center; box-sizing: border-box; width: 560px; }
#cabecera { height: 200px; background: url(${web('img/compartir.webp')}) 50% 52% / 600px; }
#pie { height: 64px; padding: 0 32px; background: #17130e; color: #fff; font: 600 13px M; }
#pie b { margin: 0 auto 0 12px; font: 800 20px B; letter-spacing: -.02em; }
#pie span { margin-right: 9px; color: #cfcac0; }
</style>
<div id="cabecera"></div>
<div id="pie"><img src="${web('img/calvos.webp')}" height="50"><b>Calvos Inc.</b><span>Alojado por</span><img src="${web('img/nubimio.svg')}" height="19"></div>`;

(async () => {
  const navegador = await chromium.launch();
  const p = await navegador.newPage({ viewport: { width: 560, height: 300 }, deviceScaleFactor: 2 });
  await p.goto(web('fotos/LEEME.txt')); // para que deje leer archivos del repositorio
  await p.setContent(PAGINA, { waitUntil: 'networkidle' });
  await p.evaluate(() => document.fonts.ready);
  for (const id of ['cabecera', 'pie']) await p.locator('#' + id).screenshot({ path: path.join(__dirname, id + '.png') });
  await navegador.close();
})();
