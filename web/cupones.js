'use strict';
// Compra de cupones. Los datos de la tarjeta van directamente a Stripe: aquí solo se crea la compra y se apunta lo que Stripe confirma.
//
// - El juego da un enlace firmado con el jugador (o un código corto, para quien no puede abrir enlaces) y pregunta aquí por las compras confirmadas.
// - Esta web no guarda nada: si se reinicia, el juego pide el repaso completo y los avisos se vuelven a leer en Stripe.
// - Cada aviso lleva el identificador de su compra, y el juego lo entrega una sola vez.
const crypto = require('node:crypto');

/** Céntimos de cada paquete, con el IVA incluido. De uno en uno se puede comprar la cantidad justa: nadie paga por cupones que no necesita. */
const PAQUETES = { 5: 699, 11: 1199, 24: 2199, 80: 6199, 130: 9999 };
const SUELTO = 149, SUELTOS = 4;
/** Los cupones que cuesta cada parcela, como en Cupones.java. */
const PARCELAS = { mediana: 80, grande: 115 };
/** @returns los céntimos de esa cantidad, o 0 si no se vende */
const precio = (n) => (Number.isInteger(n) && n > 0 && n <= SUELTOS ? n * SUELTO : PAQUETES[n] || 0);
/** Lo que cuesta de menos que comprarlos sueltos. */
const ahorro = (n) => n * SUELTO - precio(n);
/** Para qué llega cada paquete, sin que sobre ninguno. Las pruebas comprueban la suma. */
const EJEMPLOS = {
  5: ['segador_espada'],
  11: ['dragon_espada', 'dragon_pico', 'sol_espada'],
  24: ['sol_espada', 'sol_pico', 'dragon_espada', 'dragon_pico', 'segador_espada', 'segador_pico'],
};
/** Lo menos que cuesta reunir esos cupones, con los paquetes que mejor salgan. */
function minimo(n) {
  const cuesta = [0], hay = [[1, SUELTO], ...Object.entries(PAQUETES)];
  for (let k = 1; k <= n; k++) cuesta[k] = Math.min(...hay.map(([trae, vale]) => vale + cuesta[Math.max(0, k - trae)]));
  return cuesta[n];
}
/** Para qué llegan los paquetes grandes, según las parcelas que ese jugador puede conseguir. @returns [parcela o null, texto] */
function grandes(n, quedan = {}) {
  const cual = ['grande', 'mediana'].find((t) => PARCELAS[t] <= n && quedan[t] !== 0 && quedan[t] !== -1), sobran = cual && n - PARCELAS[cual];
  // Los catorce aspectos cuestan 36 cupones y los otros 33 de la Armería, uno cada uno.
  return cual ? [cual, `Una parcela ${cual}${sobran ? ` y ${cuantos(sobran)} más` : ''}`] : [null, `Los 47 aspectos y ${cuantos(n - 69)} más`];
}
const cuantos = (n) => `${n} ${n === 1 ? 'cupón' : 'cupones'}`;
/** Días para desistir del contrato (artículo 104 de la ley de consumidores). */
const PLAZO = 14;
/** Quién vende: la ley obliga a decirlo, y sin estos datos no se abre la venta real. */
const TITULAR = ['TITULAR_NOMBRE', 'TITULAR_NIF', 'TITULAR_DOMICILIO', 'TITULAR_CORREO'];
const JUGADOR = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;
const SESION = /^cs_(?:test|live)_\w{4,200}$/;
const TIPOS = ['checkout.session.completed', 'checkout.session.async_payment_succeeded', 'charge.refunded', 'charge.dispute.created', 'charge.dispute.closed'];
const VERSION = '2026-02-25.clover';
/** Tanto por ciento, incluido en el precio. Vale para toda la Unión Europea mientras lo vendido a otros países no pase de 10 000 € al año. */
const IVA = 21;
/** Dónde se vende: la Unión Europea. Fuera, cada país puede pedir sus propios impuestos desde la primera venta. */
const PAISES = 'AT BE BG CY CZ DE DK EE ES FI FR GR HR HU IE IT LT LU LV MT NL PL PT RO SE SI SK'.split(' ');
const MINUTO = 60_000, DIA = 86_400;

const hmac = (clave, texto) => crypto.createHmac('sha256', clave).update(texto).digest();
const igual = (a, b) => a.length === b.length && crypto.timingSafeEqual(a, b);

/** Firmas con la forma de Stripe: «t=segundos,v1=huella». Pueden venir varias v1. @param antes para que una firma no valga en otro sitio */
function firmaBuena(cabecera, cuerpo, clave, antes = '', ahora = Date.now()) {
  const partes = String(cabecera || '').split(',').map((p) => p.trim().split('='));
  const t = partes.find(([k]) => k === 't')?.[1];
  if (!/^\d{1,12}$/.test(t || '') || Math.abs(ahora / 1000 - Number(t)) > 300) return false;
  const buena = hmac(clave, Buffer.concat([Buffer.from(`${antes}${t}.`), cuerpo]));
  return partes.some(([k, v]) => k === 'v1' && /^[0-9a-f]{64}$/.test(v || '') && igual(Buffer.from(v, 'hex'), buena));
}

/** Lo que va en el enlace: quién compra, cuántos cupones tiene, hasta cuándo vale y cuántas parcelas de cada tamaño quedan para él (-1, si ya tiene la suya). */
function leerEnlace(enlace, secreto, ahora = Date.now()) {
  const [datos, firma, sobra] = String(enlace || '').split('.');
  if (!datos || !firma || sobra !== undefined || enlace.length > 600) return null;
  if (!igual(Buffer.from(firma, 'base64url'), hmac(secreto, `enlace.${datos}`))) return null;
  try {
    const { id, n, c, v, m, g } = JSON.parse(Buffer.from(datos, 'base64url'));
    return JUGADOR.test(id) && typeof n === 'string' && Number.isInteger(c) ? { id, nombre: n, tiene: c, caducado: !(v * 1000 > ahora), parcelas: { mediana: m, grande: g } } : null;
  } catch {
    return null;
  }
}

/** De un aviso de Stripe a lo que necesita el juego, o null si no es cosa nuestra. */
function traducir(evento) {
  const o = evento?.data?.object;
  if (!o) return null;
  if (evento.type.startsWith('checkout.session.')) return compra(o, evento.created);
  if (typeof o.payment_intent !== 'string') return null;
  if (evento.type === 'charge.refunded') return { tipo: 'devolucion', pago: o.payment_intent, devuelto: o.amount_refunded, total: o.amount, cuando: evento.created };
  // Una reclamación al banco retira el importe entero; si se gana, vuelve.
  if (evento.type === 'charge.dispute.created') return { tipo: 'reclamacion', pago: o.payment_intent, devuelto: 1, total: 1, cuando: evento.created };
  if (evento.type === 'charge.dispute.closed' && o.status === 'won') return { tipo: 'reclamacion', pago: o.payment_intent, devuelto: 0, total: 1, cuando: evento.created };
  return null;
}

function compra(s, cuando) {
  const m = s.metadata || {}, cupones = Number(m.cupones);
  if (m.origen !== 'calvoscraft' || s.payment_status !== 'paid' || !JUGADOR.test(m.jugador || '') || !Number.isInteger(cupones) || cupones < 1 || cupones > 200 || !SESION.test(s.id)) return null;
  return { tipo: 'compra', id: s.id, pago: String(s.payment_intent || ''), jugador: m.jugador, cupones, importe: s.amount_total, cuando, real: s.livemode === true };
}

/** @returns null si no está configurada: la web queda como si los cupones no existieran */
function crearCupones(env, web, avisar = console.warn) {
  const clave = (env.STRIPE_CLAVE || '').trim(), secreto = (env.CUPONES_SECRETO || '').trim(), deStripe = (env.STRIPE_AVISO || '').trim();
  if (!clave && !secreto) return null;
  if (!/^(?:sk|rk)_(?:test|live)_/.test(clave) || secreto.length < 32) {
    avisar('Cupones: falta STRIPE_CLAVE o CUPONES_SECRETO (32 letras o más). La compra queda cerrada.');
    return null;
  }
  const real = clave.slice(3).startsWith('live_');
  if (real && env.CUPONES_REAL !== 'si') {
    avisar('Cupones: la clave es de las que cobran de verdad. Para abrir la venta hace falta CUPONES_REAL=si.');
    return null;
  }
  const titular = Object.fromEntries(TITULAR.map((k) => [k, (env[k] || '').trim()]));
  const faltan = TITULAR.filter((k) => !titular[k]);
  if (real && faltan.length) {
    avisar(`Cupones: faltan los datos de quien vende (${faltan.join(', ')}). La compra queda cerrada.`);
    return null;
  }
  if (!deStripe) avisar('Cupones: falta STRIPE_AVISO. Las compras llegarán al juego en el repaso, con unos minutos de retraso.');
  const api = (env.STRIPE_API || 'https://api.stripe.com').replace(/\/+$/, '');
  const pagina = (env.STRIPE_PAGINA || 'https://checkout.stripe.com').replace(/\/+$/, '');

  const avisos = new Map(), codigos = new Map(), intentos = new Map();
  const limpiar = () => {
    const ahora = Date.now();
    for (const [k, a] of avisos) if (a.recibido < ahora - 60 * MINUTO) avisos.delete(k);
    for (const [k, c] of codigos) if (c.hasta < ahora) codigos.delete(k);
    for (const [k, l] of intentos) if (l.at(-1) < ahora - 10 * MINUTO) intentos.delete(k);
  };
  setInterval(limpiar, MINUTO).unref();

  async function stripe(ruta, campos, unaVez) {
    const r = await fetch(api + ruta, {
      method: campos ? 'POST' : 'GET',
      headers: { Authorization: `Bearer ${clave}`, 'Stripe-Version': VERSION, ...(campos && { 'Content-Type': 'application/x-www-form-urlencoded' }), ...(unaVez && { 'Idempotency-Key': unaVez }) },
      body: campos && new URLSearchParams(campos),
      signal: AbortSignal.timeout(12_000),
    });
    const cuerpo = await r.json().catch(() => ({}));
    if (!r.ok) throw Object.assign(new Error(`Stripe ${r.status} ${cuerpo.error?.code || cuerpo.error?.type || ''} ${cuerpo.error?.message || ''}`.trim()), { rechazado: r.status === 400 && cuerpo.error?.type === 'invalid_request_error' });
    return cuerpo;
  }

  let impuesto = null;
  /** El identificador del IVA en Stripe. La primera vez se da de alta solo. */
  const iva = () => (impuesto ??= (async () => {
    const { data } = await stripe('/v1/tax_rates?active=true&inclusive=true&limit=100');
    const hecho = data.find((t) => t.percentage === IVA && t.metadata?.origen === 'calvoscraft');
    return (hecho || await stripe('/v1/tax_rates', { display_name: 'IVA', percentage: String(IVA), inclusive: 'true', country: 'ES', jurisdiction: 'ES', 'metadata[origen]': 'calvoscraft' }, `iva-${IVA}`)).id;
  })().catch((e) => {
    impuesto = null;
    throw e;
  }));

  /** Al pie de la factura simplificada. Stripe pone lo demás: número correlativo, fecha, concepto, IVA y total. */
  const vende = TITULAR.filter((k) => titular[k]).map((k) => (k === 'TITULAR_NIF' ? 'NIF ' : '') + titular[k]).join(' · ');

  function apuntar(aviso) {
    if (aviso) avisos.set(aviso.tipo === 'compra' ? aviso.id : `${aviso.tipo} ${aviso.pago} ${aviso.cuando} ${aviso.devuelto}`, { ...aviso, recibido: Date.now() });
    return Boolean(aviso);
  }

  /** Todo lo confirmado desde ese momento. Stripe guarda los avisos treinta días. */
  async function repasar(desde) {
    const lista = [];
    let tras = '';
    for (let vuelta = 0; vuelta < 40; vuelta++) {
      const p = new URLSearchParams([['limit', '100'], ['created[gte]', String(desde)], ...TIPOS.map((t) => ['types[]', t]), ...(tras ? [['starting_after', tras]] : [])]);
      const { data, has_more: mas } = await stripe(`/v1/events?${p}`);
      for (const e of data) {
        const a = traducir(e);
        if (a) lista.push(a);
      }
      if (!mas || !data.length) break;
      tras = data.at(-1).id;
    }
    return lista;
  }

  /** Lo que ha comprado, de lo más reciente a lo más antiguo. De cada compra, cuántos cupones siguen sin usar y cuánto se devuelve por ellos. */
  async function historial(jugador) {
    const p = new URLSearchParams([['query', `metadata['jugador']:'${jugador.id}' AND metadata['origen']:'calvoscraft' AND status:'succeeded'`], ['limit', '20'], ['expand[]', 'data.latest_charge']]);
    const { data } = await stripe(`/v1/payment_intents/search?${p}`);
    let quedan = Math.max(0, jugador.tiene);
    return data.map((i) => {
      const cupones = Number(i.metadata.cupones), importe = i.latest_charge?.amount || i.amount || 0, devuelto = i.latest_charge?.amount_refunded || 0;
      // Se gastan primero los más antiguos: lo que queda sin usar es de las últimas compras
      const suyos = importe ? cupones - Math.round((cupones * devuelto) / importe) : 0, sinUsar = Math.min(suyos, quedan);
      quedan -= sinUsar;
      const aTiempo = Date.now() < (i.created + PLAZO * DIA) * 1000;
      return { pago: i.id, cuando: i.created * 1000, cupones, importe, devuelto, sinUsar, desistir: aTiempo && !devuelto && sinUsar ? Math.floor((importe * sinUsar) / cupones) : 0 };
    });
  }

  return {
    real,
    pagina,
    titular,
    historial,
    leerEnlace: (enlace) => leerEnlace(enlace, secreto),

    /** @returns el enlace de ese código, o null. Son ocho letras que duran un cuarto de hora: no se aciertan probando. */
    canjearCodigo(texto) {
      const c = codigos.get(String(texto || '').toUpperCase().replace(/[^A-Z0-9]/g, ''));
      return c && c.hasta > Date.now() ? c.enlace : null;
    },

    /** Crea la compra. @param cupones una cantidad con precio; @param pais uno de PAISES. @returns la dirección de la página de pago, o null si ha abierto demasiadas */
    async pagar(jugador, enlace, cupones, pais) {
      const lista = (intentos.get(jugador.id) || []).filter((t) => t > Date.now() - 10 * MINUTO);
      if (lista.length >= 12) return null;
      intentos.set(jugador.id, [...lista, Date.now()]);
      const datos = { origen: 'calvoscraft', jugador: jugador.id, nombre: jugador.nombre, cupones: String(cupones), pais, acepta: new Date().toISOString() };
      const s = await stripe('/v1/checkout/sessions', {
        mode: 'payment',
        locale: 'es',
        client_reference_id: jugador.id,
        success_url: `${web}/cupones/gracias?j=${enlace}&s={CHECKOUT_SESSION_ID}`,
        cancel_url: `${web}/cupones?j=${enlace}`,
        expires_at: String(Math.floor(Date.now() / 1000) + 35 * 60),
        'line_items[0][quantity]': '1',
        'line_items[0][price_data][currency]': 'eur',
        'line_items[0][price_data][unit_amount]': String(precio(cupones)),
        'line_items[0][price_data][product_data][name]': `${cuantos(cupones)} de CalvosCraft`,
        'line_items[0][price_data][product_data][description]': `Para el jugador ${jugador.nombre}. Contenido digital de uso exclusivo en CalvosCraft.`,
        'line_items[0][tax_rates][0]': await iva(),
        'invoice_creation[enabled]': 'true',
        'invoice_creation[invoice_data][description]': 'Factura simplificada',
        'invoice_creation[invoice_data][rendering_options][amount_tax_display]': 'include_inclusive_tax',
        ...(vende && { 'invoice_creation[invoice_data][footer]': vende }),
        ...Object.fromEntries(Object.entries(datos).flatMap(([k, v]) => [[`metadata[${k}]`, v], [`payment_intent_data[metadata][${k}]`, v]])),
      });
      if (!String(s.url).startsWith(pagina + '/')) throw new Error('Stripe ha dado una dirección de pago que no es la suya');
      return s.url;
    },

    /** A la vuelta del pago. @returns los cupones de esa compra, o 0 si aún no está confirmada */
    async confirmar(jugador, sesion) {
      if (!SESION.test(sesion || '')) return 0;
      const s = await stripe(`/v1/checkout/sessions/${sesion}`);
      const c = compra(s, s.created);
      if (c?.jugador !== jugador.id) return 0;
      apuntar(c);
      return c.cupones;
    },

    /** El comprador desiste de los cupones que no ha usado y se le devuelve su parte. El juego los retira al llegar el aviso de Stripe. @returns la compra, o null si no se puede */
    async desistir(jugador, pago) {
      const c = (await historial(jugador)).find((x) => x.pago === pago && x.desistir);
      if (!c) return null;
      const importe = String(c.desistir), nota = { 'metadata[motivo]': 'desistimiento', 'metadata[cupones]': String(c.sinUsar) };
      const { data: [sesion] } = await stripe(`/v1/checkout/sessions?${new URLSearchParams([['payment_intent', c.pago], ['expand[]', 'data.invoice']])}`);
      const linea = sesion?.invoice?.lines?.data[0]?.id;
      if (linea) {
        try {
          // La factura rectificativa devuelve ella misma el dinero
          await stripe('/v1/credit_notes', { invoice: sesion.invoice.id, 'lines[0][type]': 'invoice_line_item', 'lines[0][invoice_line_item]': linea, 'lines[0][amount]': importe, refund_amount: importe, memo: 'Factura rectificativa por desistimiento', ...nota }, `rectificar-${c.pago}`);
          return c;
        } catch (e) {
          // Solo si Stripe la ha rechazado: en cualquier otro caso podría haberse devuelto ya
          if (!e.rechazado) throw e;
          avisar(`Cupones: ${c.pago} se devuelve sin factura rectificativa. Hay que hacerla a mano.`, e.message);
        }
      }
      await stripe('/v1/refunds', { payment_intent: c.pago, amount: importe, reason: 'requested_by_customer', ...nota }, `desistir-${c.pago}`);
      return c;
    },

    /** Un aviso de Stripe, con el cuerpo tal como ha llegado. @returns el código de la respuesta */
    recibir(cabecera, cuerpo) {
      if (!deStripe || !firmaBuena(cabecera, cuerpo, deStripe)) return 400;
      let evento;
      try {
        evento = JSON.parse(cuerpo);
      } catch {
        return 400;
      }
      if (TIPOS.includes(evento.type) && evento.livemode === real) apuntar(traducir(evento));
      return 200;
    },

    /** El juego pregunta. @returns null si la firma no es suya */
    async contestar(cabecera, cuerpo) {
      if (!firmaBuena(cabecera, cuerpo, secreto, 'juego.')) return null;
      const pide = JSON.parse(cuerpo);
      for (const { codigo, enlace } of pide.codigos || []) {
        if (/^[A-Z0-9]{8}$/.test(codigo) && leerEnlace(enlace, secreto)) codigos.set(codigo, { enlace, hasta: Date.now() + 15 * MINUTO });
      }
      if (pide.completo) {
        try {
          return { real, completo: true, avisos: await repasar(Math.max(Number(pide.desde) || 0, Math.floor(Date.now() / 1000) - 30 * DIA)) };
        } catch (e) {
          avisar('Cupones:', e.message);
        }
      }
      return { real, completo: false, avisos: [...avisos.values()].map(({ recibido, ...a }) => a) };
    },
  };
}

module.exports = { PAQUETES, SUELTO, SUELTOS, PLAZO, IVA, PAISES, EJEMPLOS, PARCELAS, precio, ahorro, minimo, grandes, cuantos, crearCupones, firmaBuena, leerEnlace, traducir };
