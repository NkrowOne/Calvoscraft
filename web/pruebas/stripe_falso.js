'use strict';
// Hace de Stripe: crea compras, las cobra al pulsar «Pagar», hace sus facturas, las devuelve y manda los avisos firmados.
//   node web/pruebas/stripe_falso.js [puerto] [dirección de los avisos] [secreto de los avisos]
const http = require('node:http');
const crypto = require('node:crypto');

/** De «a[b][0]=c» a objetos. */
function anidar(pares) {
  const raiz = {};
  for (const [k, v] of pares) {
    const camino = k.replace(/\]/g, '').split('[');
    let o = raiz;
    camino.slice(0, -1).forEach((c) => { o = o[c] ??= {}; });
    o[camino.at(-1)] = v;
  }
  return raiz;
}

function crear({ avisos = '', secreto = 'whsec_prueba', clave = null } = {}) {
  const s = { sesiones: new Map(), pagos: new Map(), devoluciones: new Map(), impuestos: [], rectificativas: [], eventos: [], pedidos: [], avisos, avisar: true, caido: false };
  const id = (p) => p + crypto.randomBytes(12).toString('hex');
  const ahora = () => Math.floor(Date.now() / 1000);
  const firmar = (cuerpo, t = ahora()) => `t=${t},v1=${crypto.createHmac('sha256', secreto).update(`${t}.${cuerpo}`).digest('hex')}`;

  async function emitir(type, object) {
    const e = { id: id('evt_'), object: 'event', type, created: ahora(), livemode: false, data: { object: structuredClone(object) } };
    s.eventos.unshift(e);
    if (s.avisar) await s.enviar(e);
    return e;
  }
  s.firmar = firmar;
  s.enviar = async (e) => {
    const cuerpo = JSON.stringify(e);
    return (await fetch(s.avisos, { method: 'POST', headers: { 'Content-Type': 'application/json', 'Stripe-Signature': firmar(cuerpo) }, body: cuerpo })).status;
  };
  s.cobrar = async (cual) => {
    const x = s.sesiones.get(cual);
    if (x.payment_status === 'paid') return;
    const cargo = { id: id('ch_'), object: 'charge', amount: x.amount_total, amount_refunded: 0, payment_intent: id('pi_'), metadata: x.pi.metadata };
    s.pagos.set(cargo.payment_intent, { id: cargo.payment_intent, created: ahora(), status: 'succeeded', metadata: x.pi.metadata, latest_charge: cargo });
    Object.assign(x, { status: 'complete', payment_status: 'paid', payment_intent: cargo.payment_intent });
    if (x.factura?.enabled === 'true') x.invoice = id('in_');
    await emitir('checkout.session.completed', x);
  };
  s.devolver = async (pago, centimos) => {
    const c = s.pagos.get(pago).latest_charge;
    c.amount_refunded = Math.min(c.amount, c.amount_refunded + (centimos ?? c.amount));
    await emitir('charge.refunded', c);
  };
  s.reclamar = (pago, como = 'created', status = 'needs_response') => emitir(`charge.dispute.${como}`, { id: id('dp_'), object: 'dispute', payment_intent: pago, amount: s.pagos.get(pago).latest_charge.amount, status });

  s.servidor = http.createServer(async (req, res) => {
    let cuerpo = '';
    for await (const t of req) cuerpo += t;
    const u = new URL(req.url, 'http://x'), dar = (codigo, o) => { res.writeHead(codigo, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
    if (u.pathname.startsWith('/pagar/')) {
      const x = s.sesiones.get(u.pathname.slice(7));
      if (!x) return dar(404, {});
      if (req.method === 'POST') {
        await s.cobrar(x.id);
        res.writeHead(303, { Location: x.success_url.replace('{CHECKOUT_SESSION_ID}', x.id) });
        return res.end();
      }
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
      return res.end(`<!doctype html><meta name="viewport" content="width=device-width"><title>Pago de prueba</title><body style="font:18px system-ui;max-width:26rem;margin:3rem auto"><p>Pago de prueba (no es Stripe)</p><h1>${x.nombre}: ${(x.amount_total / 100).toFixed(2).replace('.', ',')} €</h1><form method="post"><button style="font-size:1.4rem">Pagar</button></form><p><a href="${x.cancel_url}">Volver</a></p>`);
    }
    if (s.caido) return dar(500, { error: { type: 'api_error' } });
    if (clave && req.headers.authorization !== `Bearer ${clave}`) return dar(401, { error: { type: 'invalid_request_error', message: 'clave' } });
    if (u.pathname === '/v1/checkout/sessions' && req.method === 'POST') {
      const p = anidar(new URLSearchParams(cuerpo)), a = p.line_items[0];
      s.pedidos.push({ ...p, version: req.headers['stripe-version'] });
      const x = { id: id('cs_test_'), object: 'checkout.session', created: ahora(), livemode: false, mode: p.mode, status: 'open', payment_status: 'unpaid', payment_intent: null, amount_total: a.price_data.unit_amount * a.quantity, currency: 'eur', metadata: p.metadata, invoice: null, success_url: p.success_url, cancel_url: p.cancel_url };
      if (!s.impuestos.some((t) => t.id === a.tax_rates?.[0])) return dar(400, { error: { code: 'resource_missing', type: 'invalid_request_error', message: 'tax_rates' } });
      s.sesiones.set(x.id, Object.defineProperties(x, { factura: { value: p.invoice_creation }, pi: { value: p.payment_intent_data }, nombre: { value: a.price_data.product_data.name } }));
      return dar(200, { ...x, url: `http://${req.headers.host}/pagar/${x.id}` });
    }
    if (u.pathname === '/v1/checkout/sessions') {
      const suyas = [...s.sesiones.values()].filter((x) => x.payment_intent === u.searchParams.get('payment_intent'));
      return dar(200, { data: suyas.map((x) => ({ ...x, invoice: x.invoice && { id: x.invoice, lines: { data: [{ id: x.invoice.replace('in_', 'il_'), amount: x.amount_total }] } } })) });
    }
    if (u.pathname === '/v1/tax_rates') {
      if (req.method === 'GET') return dar(200, { data: s.impuestos });
      const p = anidar(new URLSearchParams(cuerpo));
      s.impuestos.push({ ...p, id: id('txr_'), percentage: Number(p.percentage), inclusive: p.inclusive === 'true' });
      return dar(200, s.impuestos.at(-1));
    }
    if (u.pathname === '/v1/credit_notes' && req.method === 'POST') {
      const p = anidar(new URLSearchParams(cuerpo)), hecha = req.headers['idempotency-key'], x = [...s.sesiones.values()].find((y) => y.invoice === p.invoice), l = p.lines[0];
      if (s.devoluciones.has(hecha)) return dar(200, s.devoluciones.get(hecha));
      const cargo = x && s.pagos.get(x.payment_intent).latest_charge;
      if (!cargo || s.sinRectificar || l.invoice_line_item !== x.invoice.replace('in_', 'il_') || l.amount !== p.refund_amount || Number(l.amount) > cargo.amount - cargo.amount_refunded) return dar(400, { error: { type: 'invalid_request_error', message: 'credit_note' } });
      s.rectificativas.push(p);
      s.devoluciones.set(hecha, { id: id('cn_'), object: 'credit_note', invoice: p.invoice, amount: Number(l.amount) });
      await s.devolver(x.payment_intent, Number(l.amount));
      return dar(200, s.devoluciones.get(hecha));
    }
    if (u.pathname.startsWith('/v1/checkout/sessions/')) return s.sesiones.has(u.pathname.slice(22)) ? dar(200, s.sesiones.get(u.pathname.slice(22))) : dar(404, { error: { code: 'resource_missing' } });
    if (u.pathname === '/v1/refunds' && req.method === 'POST') {
      const p = new URLSearchParams(cuerpo), hecha = req.headers['idempotency-key'], pago = s.pagos.get(p.get('payment_intent'));
      if (s.devoluciones.has(hecha)) return dar(200, s.devoluciones.get(hecha));
      if (!pago || Number(p.get('amount')) > pago.latest_charge.amount - pago.latest_charge.amount_refunded) return dar(400, { error: { code: 'charge_already_refunded', type: 'invalid_request_error' } });
      const d = { id: id('re_'), object: 'refund', amount: Number(p.get('amount')), payment_intent: pago.id, status: 'succeeded' };
      s.devoluciones.set(hecha || d.id, d);
      await s.devolver(pago.id, d.amount);
      return dar(200, d);
    }
    if (u.pathname === '/v1/events') {
      const tipos = u.searchParams.getAll('types[]'), desde = Number(u.searchParams.get('created[gte]')), tope = Math.min(3, Number(u.searchParams.get('limit')));
      const l = s.eventos.filter((e) => tipos.includes(e.type) && e.created >= desde), n = l.findIndex((e) => e.id === u.searchParams.get('starting_after')) + 1;
      return dar(200, { data: l.slice(n, n + tope), has_more: l.length > n + tope });
    }
    if (u.pathname === '/v1/payment_intents/search') {
      const quien = /metadata\['jugador'\]:'([^']+)'/.exec(u.searchParams.get('query'))[1];
      return dar(200, { data: [...s.pagos.values()].filter((p) => p.metadata.jugador === quien).reverse() });
    }
    dar(404, { error: { type: 'invalid_request_error' } });
  });
  return s;
}

module.exports = { crear };
if (require.main === module) {
  const [puerto = '4242', avisos = 'http://127.0.0.1:8080/cupones/aviso', secreto] = process.argv.slice(2);
  const s = crear({ avisos, secreto });
  // Para las pruebas a mano: /devolver/pi_… y /ultimo
  const [normal] = s.servidor.listeners('request');
  s.servidor.removeAllListeners('request');
  s.servidor.on('request', async (req, res) => {
    const [, que, cual, cuanto] = req.url.split('/');
    if (que === 'devolver') {
      await s.devolver(cual === 'ultimo' ? [...s.pagos.keys()].at(-1) : cual, cuanto && Number(cuanto));
      return res.end('devuelto\n');
    }
    normal(req, res);
  });
  s.servidor.listen(Number(puerto), () => console.log(`Stripe falso en ${puerto}`));
}
