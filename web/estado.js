'use strict';
// Pregunta al servidor de Minecraft cuánta gente hay, con su protocolo de estado (el de la lista multijugador).
const net = require('node:net');
const dns = require('node:dns').promises;
const fs = require('node:fs');
const os = require('node:os');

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

/** Direcciones de la propia máquina vista desde dentro de un contenedor: la salida por defecto y la primera de cada red. */
function puertasDeEnlace(rutas = '/proc/net/route', redes = os.networkInterfaces()) {
  const puertas = [];
  try {
    for (const linea of fs.readFileSync(rutas, 'utf8').split('\n').slice(1)) {
      const [, destino, puerta] = linea.split('\t');
      if (destino === '00000000' && puerta !== '00000000') puertas.push([...Buffer.from(puerta, 'hex')].reverse().join('.'));
    }
  } catch { /* fuera de Linux no existe */ }
  for (const r of Object.values(redes).flat()) {
    if (r.family !== 'IPv4' || r.internal) continue;
    const mascara = r.netmask.split('.').map(Number);
    const primera = r.address.split('.').map((n, i) => Number(n) & mascara[i]);
    primera[3] += 1;
    puertas.push(primera.join('.'));
  }
  return [...new Set(puertas)];
}

// Cómo se suele llamar el servicio del juego. En Skyway responde por su nombre, y también con .railway.internal.
const NOMBRES = ['calvoscraft', 'minecraft', 'juego', 'servidor'];

/**
 * Dónde puede estar el servidor, por orden de preferencia. Desde dentro de un contenedor no siempre se llega a la
 * dirección pública de la propia máquina, así que también se prueba la máquina misma y los nombres internos habituales.
 */
function candidatas(publica, elegida) {
  const internas = [...puertasDeEnlace(), 'host.docker.internal', ...NOMBRES, ...NOMBRES.map((n) => `${n}.railway.internal`)];
  return [...new Set([elegida, publica, ...internas.map((h) => `${h}:25565`)].filter(Boolean))];
}

/**
 * Devuelve una función que da el estado; por mucha gente que mire la web, pregunta una vez cada `cache` ms.
 * `enLinea` es null si no se sabe: solo se da por apagado un servidor que antes contestaba y ha fallado dos veces seguidas.
 */
function crearEstado(direcciones, { cache = 10_000, espera = 3_000 } = {}) {
  let ultimo = { enLinea: null };
  let caduca = 0;
  let enCurso = null;
  let buena = null;
  let fallos = 0;

  async function probar(direccion) {
    const plazo = new Promise((_, mal) => setTimeout(() => mal(new Error('sin respuesta')), espera).unref());
    const { players, description } = await preguntar(await Promise.race([resolver(direccion), plazo]), espera);
    const estado = { enLinea: true, jugadores: entero(players?.online), maximo: entero(players?.max) };
    // La versión del juego y su última entrada de novedades viajan escondidas en la descripción (MinecraftServerMixin).
    const [, version, novedades] = /^([\w/-]{1,60})(?: ([\w-]{0,60}))?$/.exec(description?.insertion ?? '') ?? [];
    return { ...estado, ...(version && { version }), ...(novedades && { novedades }) };
  }

  /** Pregunta a todas a la vez y se queda con la primera de la lista que conteste. */
  async function buscar() {
    const respuestas = await Promise.allSettled(direcciones.map(probar));
    const i = respuestas.findIndex((r) => r.status === 'fulfilled');
    if (i < 0) throw new Error('no contesta nadie');
    if (buena !== direcciones[i]) console.log('El servidor de Minecraft contesta en', direcciones[i]);
    buena = direcciones[i];
    return respuestas[i].value;
  }

  async function mirar() {
    try {
      ultimo = await (buena ? probar(buena).catch(buscar) : buscar());
      fallos = 0;
    } catch {
      fallos++;
      if (!buena) ultimo = { enLinea: null };
      else if (fallos > 1) ultimo = { enLinea: false };
    }
    caduca = Date.now() + cache;
    enCurso = null;
    return ultimo;
  }

  return () => (Date.now() < caduca ? Promise.resolve(ultimo) : (enCurso ??= mirar()));
}

module.exports = { candidatas, crearEstado, leerRespuesta, leerVarint, paquete, puertasDeEnlace, varint };
