'use strict';
// Pregunta al servidor de Minecraft cuánta gente hay, con su protocolo de estado (el de la lista multijugador).
const net = require('node:net');
const dns = require('node:dns').promises;

const MAXIMO = 512 * 1024;

function varint(n) {
  const b = [];
  n >>>= 0;
  do {
    b.push((n & 0x7f) | (n > 0x7f ? 0x80 : 0));
    n >>>= 7;
  } while (n);
  return Buffer.from(b);
}

function paquete(...partes) {
  const cuerpo = Buffer.concat(partes);
  return Buffer.concat([varint(cuerpo.length), cuerpo]);
}

/** Lee un varint; null si aún faltan bytes. */
function leerVarint(b, desde) {
  let valor = 0;
  for (let i = 0; i < 5; i++) {
    if (desde + i >= b.length) return null;
    const c = b[desde + i];
    valor |= (c & 0x7f) << (7 * i);
    if (!(c & 0x80)) return { valor: valor >>> 0, fin: desde + i + 1 };
  }
  throw new Error('respuesta no válida');
}

/** Saca el texto de la respuesta; null si aún no ha llegado entera. */
function leerRespuesta(b) {
  const largo = leerVarint(b, 0);
  if (!largo) return null;
  if (largo.valor > MAXIMO) throw new Error('respuesta demasiado grande');
  if (b.length < largo.fin + largo.valor) return null;
  const id = leerVarint(b, largo.fin);
  const texto = id && leerVarint(b, id.fin);
  if (!texto || id.valor !== 0) throw new Error('respuesta no válida');
  return JSON.parse(b.toString('utf8', texto.fin, texto.fin + texto.valor));
}

/** Sin puerto se mira el registro SRV, como hace el propio juego. */
async function resolver(direccion) {
  const m = /^(.+?)(?::(\d+))?$/.exec(direccion);
  if (m[2]) return { host: m[1], puerto: Number(m[2]) };
  if (!net.isIP(m[1])) {
    try {
      const [srv] = await dns.resolveSrv(`_minecraft._tcp.${m[1]}`);
      if (srv) return { host: srv.name, puerto: srv.port };
    } catch { /* sin SRV: puerto de siempre */ }
  }
  return { host: m[1], puerto: 25565 };
}

function preguntar({ host, puerto }, espera) {
  return new Promise((bien, mal) => {
    let recibido = Buffer.alloc(0);
    const s = net.connect({ host, port: puerto });
    const fin = (error, valor) => {
      clearTimeout(reloj);
      s.destroy();
      if (error) mal(error);
      else bien(valor);
    };
    const reloj = setTimeout(() => fin(new Error('sin respuesta')), espera);
    s.on('error', fin);
    s.on('close', () => fin(new Error('conexión cerrada')));
    s.on('connect', () => {
      const nombre = Buffer.from(host);
      const p = Buffer.alloc(2);
      p.writeUInt16BE(puerto);
      s.write(Buffer.concat([paquete(varint(0), varint(-1), varint(nombre.length), nombre, p, varint(1)), paquete(varint(0))]));
    });
    s.on('data', (d) => {
      recibido = Buffer.concat([recibido, d]);
      try {
        const r = leerRespuesta(recibido);
        if (r) fin(null, r);
        else if (recibido.length > MAXIMO + 5) fin(new Error('respuesta demasiado grande'));
      } catch (e) {
        fin(e);
      }
    });
  });
}

const entero = (n) => (Number.isInteger(n) && n >= 0 ? n : 0);

/** Devuelve una función que da el estado; por mucha gente que mire la web, pregunta una vez cada `cache` ms. */
function crearEstado(direccion, { cache = 10_000, espera = 3_000 } = {}) {
  let ultimo = null;
  let caduca = 0;
  let enCurso = null;

  async function mirar() {
    try {
      const plazo = new Promise((_, mal) => setTimeout(() => mal(new Error('sin respuesta')), espera).unref());
      const destino = await Promise.race([resolver(direccion), plazo]);
      const { players } = await preguntar(destino, espera);
      ultimo = { enLinea: true, jugadores: entero(players?.online), maximo: entero(players?.max) };
    } catch {
      ultimo = { enLinea: false };
    }
    caduca = Date.now() + cache;
    enCurso = null;
    return ultimo;
  }

  return () => (Date.now() < caduca ? Promise.resolve(ultimo) : (enCurso ??= mirar()));
}

module.exports = { crearEstado, leerRespuesta, leerVarint, paquete, varint };
