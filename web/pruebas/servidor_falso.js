'use strict';
// Hace de servidor de Minecraft, solo para la pregunta de estado.
//   node web/pruebas/servidor_falso.js [puerto] [jugadores] [máximo]
const net = require('node:net');
const { leerVarint, paquete, varint } = require('../estado');

function crear(jugadores = 3, maximo = 10, trozos = false, description = 'CalvosCraft ñ') {
  return net.createServer((s) => {
    let recibido = Buffer.alloc(0);
    s.on('error', () => {});
    s.on('data', async (d) => {
      recibido = Buffer.concat([recibido, d]);
      // Contesta cuando han llegado los dos paquetes: saludo y petición.
      const saludo = leerVarint(recibido, 0);
      if (!saludo || recibido.length < saludo.fin + saludo.valor + 2) return;
      const texto = Buffer.from(JSON.stringify({ version: { name: '26.3', protocol: 1 }, players: { online: jugadores, max: maximo }, description }));
      const respuesta = paquete(varint(0), varint(texto.length), texto);
      if (!trozos) return s.write(respuesta);
      for (const b of respuesta) {
        s.write(Buffer.from([b]));
        await new Promise(setImmediate);
      }
    });
  });
}

module.exports = { crear };
if (require.main === module) {
  const [puerto = 25565, jugadores = 3, maximo = 10] = process.argv.slice(2).map(Number);
  crear(jugadores, maximo).listen(puerto, () => console.log(`Servidor falso en ${puerto}: ${jugadores}/${maximo}`));
}
