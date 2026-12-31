'use strict';
// Saca del juego lo que se vende por cupones. «node web/pruebas/catalogo.js» escribe web/catalogo.js; las pruebas avisan si se queda atrás.
const fs = require('node:fs');
const path = require('node:path');

const leer = (cual) => fs.readFileSync(path.join(__dirname, '../../mod/src/main/java/gg/calvos/craft/juego', cual), 'utf8');

/** @returns [nombre, cupones] de cada cosa, por grupos y de menos a más */
function catalogo() {
  const cupones = leer('Cupones.java'), bazar = leer('Bazar.java'), aspectos = leer('Aspectos.java');
  const equivale = JSON.parse(cupones.match(/int\[\]\[\] EQUIVALE = (.+);/)[1].replace(/_/g, '').replaceAll('{', '[').replaceAll('}', ']'));
  const objetos = leer('Feria.java'), solo = cupones.match(/SOLO_MONEDAS = Set\.of\((.+)\);/)[1] + objetos.match(/boolean espalda\(\) \{\s+return (.+);/)[1];
  const [, calva, melena, resto] = bazar.match(/case CALVA -> a != null \? \d+ : (\d+);\s+case MELENA -> a != null \? \d+ : (\d+);\s+default -> a != null \? \d+ : (\d+);/);
  const monedas = { CALVA: calva, MELENA: melena, MECHON: resto };
  const ordenar = (l) => l.sort((a, b) => a[1] - b[1] || a[0].localeCompare(b[0], 'es'));
  const feria = [...objetos.matchAll(/new Objeto\("(\w+)", "([^"]+)", Rareza\.(\w+), Clase\.(\w+), .+, (null|"[^"]*")\)(?:\.por\((\d+)\))?,?$/gm)].map(([, clave, nombre, rareza, clase, como, precio]) => {
    const vale = como === 'null' && !solo.includes(`"${clave}"`) && equivale.find(([desde]) => Number(precio || monedas[rareza]) >= desde);
    return { nombre, clase, cupones: vale ? vale[1] : 0 };
  });
  const de = (clase) => ordenar(feria.filter((o) => o.clase === clase && o.cupones).map((o) => [o.nombre, o.cupones]));
  return {
    'Aspectos por material': [...aspectos.matchAll(/new Aspecto\("\w+", "([^"]+)", Armas\.Tipo\.\w+, Material\.\w+, 0, (\d+), /g)].map(([, nombre, n]) => [nombre, Number(n)]).sort((a, b) => a[1] - b[1]),
    Instrumentos: de('INSTRUMENTO'),
    Juguetes: de('JUGUETE'),
    'Aspectos de la Armería': ordenar([...aspectos.matchAll(/new Aspecto\("\w+", "([^"]+)", Armas\.Tipo\.\w+, (?:\d+|NORMAL), "/g)].map(([, nombre]) => [nombre, 1])),
  };
}

module.exports = { catalogo };

if (require.main === module) {
  const grupos = Object.entries(catalogo()).map(([grupo, l]) => `  '${grupo}': [\n${l.map(([nombre, n]) => `    ['${nombre}', ${n}],\n`).join('')}  ],\n`).join('');
  fs.writeFileSync(path.join(__dirname, '../catalogo.js'), `'use strict';\n// Lo que se vende por cupones, además de las parcelas. Lo escribe pruebas/catalogo.js con los datos del juego: no lo cambies a mano.\nmodule.exports = {\n${grupos}};\n`);
}
