'use strict';
// Compra completa contra un Stripe de mentira: enlace del juego, página, pago, aviso firmado, repaso y devolución.
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { crear } = require('./stripe_falso');
const { catalogo } = require('./catalogo');
const { EJEMPLOS, PAISES, PARCELAS, crearCupones, grandes, minimo, precio } = require('../cupones');

const SECRETO = 'un-secreto-de-prueba-con-32-letras-o-mas';
const CLAVE = 'sk_test_de_mentira';
const PUERTO = 19080 + (process.pid % 1000);
const url = `http://127.0.0.1:${PUERTO}`;
const EDGAR = '6b3c1f0e-1111-4222-8333-444455556666', OTRO = '6b3c1f0e-1111-4222-8333-444455557777';
const stripe = crear({ avisos: `${url}/cupones/aviso`, secreto: 'whsec_x', clave: CLAVE });
let web, registro = '';

const firma = (texto, clave = SECRETO) => crypto.createHmac('sha256', clave).update(texto).digest('base64url');
/** Lo mismo que hace el juego. */
function enlace({ id = EDGAR, n = 'NkrowOne', c = 0, v = Date.now() / 1000 + 1800, m, g } = {}, clave) {
  const datos = Buffer.from(JSON.stringify({ id, n, c, v: Math.floor(v), m, g })).toString('base64url');
  return `${datos}.${firma(`enlace.${datos}`, clave)}`;
}
async function juego(pide = {}, { clave = SECRETO, t = Math.floor(Date.now() / 1000) } = {}) {
  const cuerpo = JSON.stringify(pide);
  const v1 = crypto.createHmac('sha256', clave).update(`juego.${t}.${cuerpo}`).digest('hex');
  const r = await fetch(`${url}/cupones/juego`, { method: 'POST', headers: { 'X-Calvos-Firma': `t=${t},v1=${v1}` }, body: cuerpo });
  return r.ok ? r.json() : r.status;
}
const pon = (ruta, campos) => fetch(url + ruta, { method: 'POST', redirect: 'manual', body: new URLSearchParams(campos) });
const pagar = (campos = {}) => pon('/cupones/pagar', { j: enlace(), cupones: '11', pais: 'ES', acepto: 'si', mayor: 'si', ...campos });
/** Compra de principio a fin. @returns la última compra que hay en Stripe */
async function comprar(campos) {
  const r = await pagar(campos);
  assert.equal(r.status, 303);
  const vuelta = await fetch(r.headers.get('location'), { method: 'POST', redirect: 'manual' });
  return { sesion: [...stripe.sesiones.values()].at(-1), vuelta: vuelta.headers.get('location') };
}
const suyos = (r, sesion) => r.avisos.filter((a) => a.id === sesion.id || a.pago === sesion.payment_intent);

before(async () => {
  const puerto = await new Promise((bien) => stripe.servidor.listen(0, '127.0.0.1', () => bien(stripe.servidor.address().port)));
  web = spawn(process.execPath, [path.join(__dirname, '../servidor.js')], {
    env: { ...process.env, PORT: PUERTO, DESCARGAS: '/no-hay', MC_DIRECCION: '127.0.0.1:1', WEB_URL: url, GITHUB_API: 'http://127.0.0.1:1', GITHUB_VERSIONES: 'http://127.0.0.1:1', STRIPE_CLAVE: CLAVE, STRIPE_AVISO: 'whsec_x', CUPONES_SECRETO: SECRETO, STRIPE_API: `http://127.0.0.1:${puerto}`, STRIPE_PAGINA: `http://127.0.0.1:${puerto}` },
  });
  web.stderr.on('data', (t) => { registro += t; });
  await new Promise((bien) => web.stdout.once('data', bien));
});
after(() => { web.kill(); stripe.servidor.close(); stripe.servidor.closeAllConnections(); });

test('configuración: sin claves no hay cupones, y la clave que cobra de verdad exige permiso expreso', () => {
  const con = (env) => crearCupones(env, url, () => {});
  assert.equal(con({}), null);
  assert.equal(con({ STRIPE_CLAVE: 'sk_test_a', CUPONES_SECRETO: 'corto' }), null);
  assert.equal(con({ STRIPE_CLAVE: 'pk_test_a', CUPONES_SECRETO: SECRETO }), null, 'la clave pública no vale');
  assert.equal(con({ STRIPE_CLAVE: 'sk_live_a', CUPONES_SECRETO: SECRETO }), null);
  const real = { STRIPE_CLAVE: 'sk_live_a', CUPONES_SECRETO: SECRETO, CUPONES_REAL: 'si', TITULAR_NOMBRE: 'a', TITULAR_NIF: 'b', TITULAR_DOMICILIO: 'c', TITULAR_CORREO: 'd' };
  assert.equal(con(real).real, true);
  for (const k of ['CUPONES_REAL', 'TITULAR_NOMBRE', 'TITULAR_NIF', 'TITULAR_DOMICILIO', 'TITULAR_CORREO']) assert.equal(con({ ...real, [k]: '' }), null, `sin ${k} no se vende`);
  assert.equal(con({ STRIPE_CLAVE: 'rk_test_a', CUPONES_SECRETO: SECRETO }).real, false);
});

test('precios: cada ejemplo gasta su paquete entero, y los aspectos de la página son los del juego', () => {
  const aspectos = JSON.parse(fs.readFileSync(path.join(__dirname, '../publico/aspectos.json')));
  for (const [n, claves] of Object.entries(EJEMPLOS)) assert.equal(claves.reduce((suma, k) => suma + aspectos.find((a) => a.clave === k).cupones, 0), Number(n));
  const java = fs.readFileSync(path.join(__dirname, '../../mod/src/main/java/gg/calvos/craft/juego/Aspectos.java'), 'utf8');
  const suyos = [...java.matchAll(/new Aspecto\("(\w+)", "([^"]+)", Armas\.Tipo\.\w+, Material\.(\w+), 0, (\d+), "([^"]+)"\)/g)].map(([, clave, nombre, para, cupones, que]) => [clave, nombre, para.toLowerCase(), Number(cupones), que]);
  assert.deepEqual(aspectos.map((a) => [a.clave, a.nombre, a.para, a.cupones, a.que]), suyos, 'si cambian, ejecuta web/portada/cupones/empaquetar.py');
  assert.deepEqual([1, 4, 5, 11, 24, 80, 130].map(precio), [149, 596, 699, 1199, 2199, 6199, 9999]);
  for (const n of [0, -1, 1.5, 7, 28, 140, NaN]) assert.equal(precio(n), 0);
});

test('catálogo: es el del juego, sin nada que se lleve a la espalda, y la página lo enseña entero con euros', async () => {
  assert.deepEqual(require('../catalogo'), catalogo(), 'ejecuta «node web/pruebas/catalogo.js»');
  const nombres = Object.values(catalogo()).flat().map(([nombre]) => nombre);
  assert.equal(nombres.length, 69);
  for (const no of ['Guitarra española', 'Alas de plumas', 'Farolillo de verbena', 'Búho mensajero', 'Paraguas', 'Pistola de agua', 'Cencerro', 'Silbato', 'Bocina del Campeón']) assert.ok(!nombres.includes(no), no);
  const html = await (await fetch(`${url}/cupones`)).text(), lista = html.slice(html.indexOf('class="lista"'), html.indexOf('</details>'));
  for (const nombre of nombres) assert.ok(lista.includes(nombre), nombre);
  assert.ok(lista.includes('3 cupones<span>4,47\u00a0€') && lista.includes('80 cupones<span>61,99\u00a0€') && html.includes('De 1 a 3 cupones (de 1,49\u00a0€ a 4,47\u00a0€)'));
});

test('con la venta abierta, la portada y la guía dejan de decir que nada se compra con dinero', async () => {
  const puerto = PUERTO + 1000, otra = spawn(process.execPath, [path.join(__dirname, '../servidor.js')], {
    env: { ...process.env, PORT: puerto, DESCARGAS: '/no-hay', MC_DIRECCION: '127.0.0.1:1', WEB_URL: url, GITHUB_API: 'http://127.0.0.1:1', GITHUB_VERSIONES: 'http://127.0.0.1:1', STRIPE_CLAVE: 'sk_live_de_mentira', STRIPE_AVISO: 'whsec_x', CUPONES_SECRETO: SECRETO, CUPONES_REAL: 'si', STRIPE_API: 'http://127.0.0.1:1', TITULAR_NOMBRE: 'a', TITULAR_NIF: 'b', TITULAR_DOMICILIO: 'c', TITULAR_CORREO: 'ventas@ejemplo.es' },
  });
  try {
    await new Promise((bien) => otra.stdout.once('data', bien));
    const ver = async (desde, ruta) => (await fetch(`http://127.0.0.1:${desde}${ruta}`)).text();
    const [antes, guia, luego, guiaLuego, compra] = await Promise.all([ver(PUERTO, '/'), ver(PUERTO, '/ayuda'), ver(puerto, '/'), ver(puerto, '/ayuda'), ver(puerto, '/cupones')]);
    assert.ok(antes.includes('nunca con dinero real. Construye') && !antes.includes('/cupones') && guia.includes('<p>No. Las monedas') && !guia.includes('cupones'));
    assert.ok(!luego.includes('nunca con dinero real. Construye') && luego.includes('o con <a href="/cupones">cupones</a>') && luego.includes('dinero real ni cupones'));
    assert.ok(!guiaLuego.includes('<p>No. Las monedas') && guiaLuego.includes('<p>Solo <a href="#cupones">cupones</a>') && guiaLuego.includes('mailto:ventas@ejemplo.es'));
    assert.ok(compra.includes('mailto:ventas@ejemplo.es') && !compra.includes('pendiente') && !compra.includes('Modo de prueba'));
  } finally {
    otra.kill();
  }
});

test('parcelas: cuestan lo mismo que en el juego y solo se ofrecen a quien puede conseguirlas', async () => {
  const java = fs.readFileSync(path.join(__dirname, '../../mod/src/main/java/gg/calvos/craft/juego/Cupones.java'), 'utf8');
  assert.deepEqual(JSON.parse(java.match(/int\[\]\[\] PAQUETES = (.+);/)[1].replaceAll('{', '[').replaceAll('}', ']')).map(([n, vale]) => [vale, precio(n)]).filter(([a, b]) => a !== b), []);
  assert.deepEqual([minimo(1), minimo(PARCELAS.mediana), minimo(PARCELAS.grande)], [149, 6199, 9597]);
  // Cuanto más grande, más barato sale cada cupón.
  for (const [i, n] of [5, 11, 24, 80, 130].entries()) assert.ok(precio(n) / n < precio([1, 5, 11, 24, 80][i]) / [1, 5, 11, 24, 80][i], n);
  assert.deepEqual([grandes(80, { mediana: 3, grande: 2 }), grandes(130, { mediana: 3, grande: 2 })], [['mediana', 'Una parcela mediana'], ['grande', 'Una parcela grande y 15 cupones más']]);
  assert.deepEqual([grandes(80, { mediana: -1, grande: 2 }), grandes(130, { mediana: 3, grande: 0 })], [[null, 'Los 47 aspectos y 11 cupones más'], ['mediana', 'Una parcela mediana y 50 cupones más']]);
  const ve = async (m, g) => (await fetch(`${url}/cupones?j=${enlace({ m, g })}`)).text();
  const libre = await ve(51, 1), nada = await ve(-1, 0);
  assert.ok(libre.includes('Quedan 51 libres') && libre.includes('Queda 1 libre') && libre.includes('Una parcela grande y 15 cupones más'));
  assert.ok(nada.includes('Ya tienes una') && nada.includes('Ahora no queda ninguna libre') && nada.includes('Los 47 aspectos y 61 cupones más') && !nada.includes('Una parcela mediana'));
});

test('página: con el enlace del juego enseña quién compra, los precios y el modo de prueba', async () => {
  const r = await fetch(`${url}/cupones?j=${enlace({ n: '<b>Mal</b>', c: 3 })}`), html = await r.text();
  assert.equal(r.status, 200);
  assert.equal(r.headers.get('cache-control'), 'no-store');
  assert.match(r.headers.get('content-security-policy'), /form-action 'self' http:\/\/127\.0\.0\.1:\d+$/);
  assert.ok(html.includes('&#60;b&#62;Mal') && !html.includes('<b>Mal'), 'el nombre va escapado');
  assert.ok(html.includes('Tienes <b>3 cupones</b>') && html.includes('Modo de prueba') && html.includes('Ahorras 4,40\u00a0€') && !html.includes('{{') && !html.includes('<!--si:'));
  for (const [, ruta] of html.matchAll(/(?:src|href|data-\w+)="(\/[^"#]+)"/g)) assert.equal((await fetch(url + ruta)).status, 200, ruta);
});

test('condiciones: están completas y, sin los datos de quien vende, dicen que son un borrador', async () => {
  const r = await fetch(`${url}/cupones/condiciones`), html = await r.text();
  assert.equal(r.status, 200);
  assert.ok(html.includes('Borrador.') && html.includes('(pendiente de indicar)') && !html.includes('{{') && !html.includes('undefined') && !html.includes('<!--si:'));
  for (const [, n] of html.matchAll(/href="#(\w+)"/g)) assert.ok(html.includes(`id="${n}"`), n);
});

test('página: un enlace falso, cambiado o caducado no deja comprar', async () => {
  const [datos, f] = enlace().split('.');
  const otros = Buffer.from(JSON.stringify({ id: OTRO, n: 'x', c: 99, v: 9e9 })).toString('base64url');
  for (const j of [enlace({}, 'otra-clave'), `${otros}.${f}`, datos, `${datos}.`, enlace({ v: Date.now() / 1000 - 1 }), 'a.b.c', 'x'.repeat(5000)]) {
    assert.ok((await (await fetch(`${url}/cupones?j=${j}`)).text()).includes('Se compran desde el juego'), j.slice(0, 40));
    assert.equal((await pagar({ j })).status, 400);
  }
  assert.equal(stripe.sesiones.size, 0);
});

test('pago: hace falta aceptar, y solo existen los cinco paquetes y de uno a cuatro sueltos', async () => {
  assert.equal((await pagar({ acepto: '' })).status, 400);
  assert.equal((await pagar({ mayor: '' })).status, 400, 'sin decir que es mayor de edad o que tiene permiso');
  for (const cupones of ['7', '-5', '11.5', '1000', '']) assert.equal((await pagar({ cupones })).status, 400, cupones);
  for (const sueltos of ['0', '-1', '1.5', '6', '99', 'x']) assert.equal((await pagar({ cupones: 'sueltos', sueltos })).status, 400, sueltos);
  for (const pais of ['MX', 'GB', 'es', '']) assert.equal((await pagar({ pais })).status, 400, `fuera de la Unión Europea: ${pais}`);
  assert.equal(PAISES.length, 27);
  const html = await (await fetch(`${url}/cupones?j=${enlace()}`)).text();
  assert.ok(html.includes('<option value="ES" selected>España</option>') && html.match(/<option/g).length === 27);
  assert.equal(stripe.sesiones.size, 0);
});

test('compra: lo que se pide a Stripe, el aviso firmado y la entrega al juego', async () => {
  const { sesion, vuelta } = await comprar();
  const p = stripe.pedidos.at(-1), articulo = p.line_items[0].price_data;
  assert.equal(p.mode, 'payment');
  assert.equal(p.managed_payments, undefined, 'sus condiciones no admiten la moneda de un juego');
  assert.deepEqual([articulo.currency, articulo.unit_amount, articulo.product_data.name], ['eur', '1199', '11 cupones de CalvosCraft']);
  const [iva] = stripe.impuestos;
  assert.deepEqual([p.line_items[0].tax_rates[0], iva.percentage, iva.inclusive, iva.country], [iva.id, 21, true, 'ES']);
  assert.deepEqual([p.invoice_creation.enabled, p.invoice_creation.invoice_data.description, p.invoice_creation.invoice_data.rendering_options.amount_tax_display], ['true', 'Factura simplificada', 'include_inclusive_tax']);
  assert.deepEqual([p.metadata.jugador, p.metadata.pais], [EDGAR, 'ES']);
  assert.deepEqual(p.payment_intent_data.metadata, p.metadata, 'una devolución se reconoce por el pago');
  assert.ok(!Number.isNaN(Date.parse(p.metadata.acepta)), 'queda constancia de que aceptó');

  const r = await juego();
  assert.equal(r.real, false);
  const [aviso] = suyos(r, sesion);
  assert.deepEqual([aviso.tipo, aviso.id, aviso.jugador, aviso.cupones, aviso.importe, aviso.real], ['compra', sesion.id, EDGAR, 11, 1199, false]);
  const html = await (await fetch(vuelta)).text();
  assert.ok(html.includes('11 cupones para NkrowOne'));
  assert.ok((await (await fetch(`${url}/cupones?j=${enlace()}`)).text()).includes('Tus compras'));
});

test('sueltos: se pagan los justos', async () => {
  const { sesion } = await comprar({ cupones: 'sueltos', sueltos: '1' });
  assert.deepEqual([sesion.amount_total, sesion.nombre], [149, '1 cupón de CalvosCraft']);
  assert.equal(suyos(await juego(), sesion)[0].cupones, 1);
  assert.equal(stripe.impuestos.length, 1, 'el IVA se da de alta una sola vez');
});

test('Pro: el paquete más grande llega entero', async () => {
  const { sesion } = await comprar({ cupones: '130' });
  assert.deepEqual([sesion.amount_total, suyos(await juego(), sesion)[0].cupones], [9999, 130]);
});

test('avisos: repetidos, cuentan una vez; sin firma, viejos o cambiados, ninguna', async () => {
  const { sesion } = await comprar();
  const evento = stripe.eventos.find((e) => e.data.object.id === sesion.id);
  for (let i = 0; i < 3; i++) assert.equal(await stripe.enviar(evento), 200);
  assert.equal(suyos(await juego(), sesion).length, 1);

  const falso = JSON.stringify({ ...evento, data: { object: { ...evento.data.object, id: 'cs_test_inventada' } } });
  const viejo = stripe.firmar(falso, Math.floor(Date.now() / 1000) - 900);
  for (const cabecera of [undefined, '', 't=1,v1=00', viejo, stripe.firmar(JSON.stringify(evento)), stripe.firmar(falso).replace(/.$/, (c) => (c === '0' ? '1' : '0'))]) {
    const r = await fetch(`${url}/cupones/aviso`, { method: 'POST', headers: cabecera === undefined ? {} : { 'Stripe-Signature': cabecera }, body: falso });
    assert.equal(r.status, 400);
  }
  assert.ok(!(await juego()).avisos.some((a) => a.id === 'cs_test_inventada'));
});

test('avisos: las compras ajenas a los cupones y las que cambian la cantidad no entregan nada', async () => {
  const base = { id: 'cs_test_ajena', payment_status: 'paid', payment_intent: 'pi_1', metadata: { origen: 'calvoscraft', jugador: EDGAR, cupones: '10' } };
  const mal = [{ metadata: {} }, { payment_status: 'unpaid' }, { metadata: { ...base.metadata, cupones: '5000' } }, { metadata: { ...base.metadata, jugador: 'x' } }];
  for (const cambio of mal) assert.equal(await stripe.enviar({ type: 'checkout.session.completed', created: 1, livemode: false, data: { object: { ...base, ...cambio } } }), 200);
  assert.equal(await stripe.enviar({ type: 'checkout.session.completed', created: 1, livemode: true, data: { object: base } }), 200, 'un pago real no se mezcla con los de prueba');
  assert.ok(!(await juego()).avisos.some((a) => a.id === 'cs_test_ajena'));
});

test('repaso: si el aviso se pierde, el juego lo recupera de Stripe, aunque haya muchas páginas', async () => {
  stripe.avisar = false;
  try {
    const compras = [];
    for (let i = 0; i < 4; i++) compras.push((await comprar({ cupones: '5', j: enlace({ id: OTRO }) })).sesion);
    assert.equal(compras.flatMap((s) => suyos({ avisos: [] }, s)).length, 0);
    const r = await juego({ completo: true, desde: 0 });
    assert.equal(r.completo, true);
    for (const s of compras) assert.equal(suyos(r, s).length, 1);
  } finally {
    stripe.avisar = true;
  }
});

test('devoluciones: entera, por partes y reclamación al banco', async () => {
  const { sesion } = await comprar(), pago = sesion.payment_intent;
  await stripe.devolver(pago, 333);
  await stripe.devolver(pago);
  await stripe.reclamar(pago);
  await stripe.reclamar(pago, 'closed', 'lost');
  await stripe.reclamar(pago, 'closed', 'won');
  const l = suyos(await juego(), sesion).filter((a) => a.tipo !== 'compra').map((a) => [a.tipo, a.devuelto / a.total]);
  assert.deepEqual(l, [['devolucion', 333 / 1199], ['devolucion', 1], ['reclamacion', 1], ['reclamacion', 0]]);
});

test('desistimiento: devuelve solo lo que no se ha usado, una vez, y a nadie más', async () => {
  const id = '6b3c1f0e-1111-4222-8333-444455558888', { sesion } = await comprar({ j: enlace({ id }) }), pago = sesion.payment_intent;
  const pide = (c, mas = {}) => pon('/cupones/desistir', { j: enlace({ id, c }), pago, ...mas }), devuelto = () => stripe.pagos.get(pago).latest_charge.amount_refunded;
  assert.equal((await pide(0, { confirmo: 'si' })).status, 400, 'ya los ha usado');
  assert.equal((await pide(7, { confirmo: 'si', j: enlace({ id: OTRO, c: 7 }) })).status, 400, 'la compra es de otro');
  const antes = await (await pide(7)).text();
  assert.ok(antes.includes('Confirmar desistimiento') && antes.includes('7 cupones') && antes.includes('7,63'));
  assert.equal(devuelto(), 0, 'hasta que no lo confirma, no se devuelve nada');
  assert.ok((await (await pide(7, { confirmo: 'si' })).text()).includes('Desistimiento registrado'));
  assert.equal((await pide(7, { confirmo: 'si' })).status, 400);
  assert.equal(devuelto(), 763);
  const rectifica = stripe.rectificativas.filter((r) => r.invoice === sesion.invoice);
  assert.deepEqual(rectifica.map((r) => [r.refund_amount, r.lines[0].amount, r.metadata.motivo]), [['763', '763', 'desistimiento']], 'con su factura rectificativa');
  const [aviso] = suyos(await juego(), sesion).filter((a) => a.tipo === 'devolucion');
  assert.equal(Math.round((11 * aviso.devuelto) / aviso.total), 7, 'el juego retira los mismos');
  stripe.pagos.get(pago).latest_charge.amount_refunded = 0;
  stripe.pagos.get(pago).created -= 15 * 86400;
  assert.equal((await pide(11, { confirmo: 'si' })).status, 400, 'pasados los catorce días');
});

test('desistimiento: si no se puede hacer la factura rectificativa, el dinero se devuelve igual y queda dicho', async () => {
  const id = '6b3c1f0e-1111-4222-8333-444455559999', { sesion } = await comprar({ j: enlace({ id }) }), pago = sesion.payment_intent;
  const devuelto = () => stripe.pagos.get(pago).latest_charge.amount_refunded, confirma = () => pon('/cupones/desistir', { j: enlace({ id, c: 11 }), pago, confirmo: 'si' });
  stripe.caido = true;
  assert.equal((await confirma()).status, 502);
  stripe.caido = false;
  assert.equal(devuelto(), 0);
  stripe.sinRectificar = true;
  try {
    assert.equal((await confirma()).status, 200);
  } finally {
    stripe.sinRectificar = false;
  }
  assert.equal(devuelto(), 1199);
  assert.ok(registro.includes(`${pago} se devuelve sin factura rectificativa`));
});

test('juego: sin su firma, con otra clave o con una pregunta vieja no se contesta', async () => {
  assert.equal(await juego({}, { clave: 'otra' }), 403);
  assert.equal(await juego({}, { t: Math.floor(Date.now() / 1000) - 900 }), 403);
  assert.equal((await fetch(`${url}/cupones/juego`, { method: 'POST', body: '{}' })).status, 403);
  // La firma del aviso y la del juego no valen una por otra.
  const t = Math.floor(Date.now() / 1000), v1 = crypto.createHmac('sha256', SECRETO).update(`${t}.{}`).digest('hex');
  assert.equal((await fetch(`${url}/cupones/juego`, { method: 'POST', headers: { 'X-Calvos-Firma': `t=${t},v1=${v1}` }, body: '{}' })).status, 403);
});

test('código: quien juega en móvil o consola lo escribe y llega a su compra', async () => {
  const suyo = enlace({ n: '.Movil' });
  await juego({ codigos: [{ codigo: 'K7M2QX4B', enlace: suyo }, { codigo: 'MALO1111', enlace: enlace({}, 'otra') }] });
  const r = await pon('/cupones/codigo', { codigo: ' k7m2-qx4b ' });
  assert.equal(r.status, 303);
  assert.equal(r.headers.get('location'), `/cupones?j=${suyo}`);
  for (const codigo of ['MALO1111', 'ZZZZZZZZ', '']) assert.equal((await pon('/cupones/codigo', { codigo })).status, 400);
});

test('si Stripe no contesta, se dice que no se ha cobrado nada', async () => {
  stripe.caido = true;
  try {
    const r = await pagar({ j: enlace({ id: OTRO }) });
    assert.equal(r.status, 502);
    assert.ok((await r.text()).includes('No se te ha cobrado nada'));
    assert.equal((await fetch(`${url}/cupones?j=${enlace()}`)).status, 200);
    assert.equal((await juego({ completo: true, desde: 1 })).completo, false, 'el juego sabe que tiene que repetir el repaso');
  } finally {
    stripe.caido = false;
  }
});

test('gracias: nadie ve la compra de otro, y sin confirmar no se promete nada', async () => {
  const { sesion } = await comprar();
  for (const [j, s] of [[enlace({ id: OTRO }), sesion.id], [enlace(), 'cs_test_noexiste'], [enlace(), '../events'], [enlace(), '']]) {
    const html = await (await fetch(`${url}/cupones/gracias?j=${j}&s=${encodeURIComponent(s)}`)).text();
    assert.ok(html.includes('Falta la confirmación del pago'), s);
  }
});

test('peticiones raras: tamaño, método y direcciones que no existen', async () => {
  assert.equal((await fetch(`${url}/cupones/pagar`, { method: 'POST', body: 'x'.repeat(200_000) })).status, 413);
  assert.equal((await fetch(`${url}/cupones/pagar`)).status, 404);
  assert.equal((await fetch(`${url}/cupones`, { method: 'DELETE' })).status, 405);
  assert.equal((await fetch(`${url}/cupones/otra`)).status, 404);
  assert.equal((await fetch(`${url}/`, { method: 'POST' })).status, 405);
  assert.ok(!registro.includes(CLAVE) && !registro.includes(SECRETO), 'las claves no salen en el registro');
});
