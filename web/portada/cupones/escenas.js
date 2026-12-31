const R = (s) => () => (s = (s * 16807) % 2147483647) / 2147483647;
export async function textura(L) { const t = await L.texturas(); t.lienzo.style.width = '100%'; document.body.append(t.lienzo); }
async function varios(L, s, lista) { for (const [x, y, z, rx, ry, rz, e = 1] of lista) { const t = await L.cupon(); t.position.set(x, y, z); t.rotation.set(rx, ry, rz); t.scale.setScalar(e); s.add(t); } }
function chispas(L, s, lista) { const T = L.THREE, f = new T.Shape(); for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, r = i % 2 ? .2 : 1; f[i ? 'lineTo' : 'moveTo'](r * Math.cos(a), r * Math.sin(a)); } const g = new T.ShapeGeometry(f); for (const [x, y, z, e, c = 0xffe9a8] of lista) { const m = new T.Mesh(g, new T.MeshBasicMaterial({ color: c, toneMapped: false })); m.position.set(x, y, z); m.scale.setScalar(e); s.add(m); } }

export async function p1(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  await varios(L, s, [[0, 0, 0, -.16, -.38, .2, 1.18]]); chispas(L, s, [[-1.3, .8, .3, .16], [1.28, .62, .3, .1], [-1.16, -.72, .3, .09], [1.2, -.78, .3, .14]]); pinta(); }
export async function p6(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  const l = []; for (let i = 0; i < 6; i++) { const a = 1.02 - i * .3; l.push([-Math.sin(a) * .98 , Math.cos(a) * .98 - .92, -.55 + i * .2, -.1, -.18, a + .06, .92]); } await varios(L, s, l);
  chispas(L, s, [[-1.62, .86, .3, .13], [1.55, .78, .3, .17], [-1.7, -.5, .3, .08], [1.66, -.62, .3, .1]]); pinta(); }
export async function p13(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  const l = []; for (let i = 0; i < 7; i++) { const a = 1.24 - i * .39; l.push([-Math.sin(a) * 1.36, Math.cos(a) * 1.22 - .66, -1.5 + i * .13, -.06, -.12, a, .8]); }
  for (let i = 0; i < 5; i++) { const a = .86 - i * .36; l.push([-Math.sin(a) * .86, Math.cos(a) * .86 - .86, -.4 + i * .17, -.08, -.14, a, .86]); } l.push([0, -.42, .75, -.12, -.2, .1, .92]);
  await varios(L, s, l); chispas(L, s, [[-1.86, .9, .3, .13], [1.9, .72, .3, .17], [-1.94, -.42, .3, .09], [1.86, -.6, .3, .11], [.2, 1.42, .2, .1]]); pinta(); }

function cofre(L) { const T = L.THREE, g = new T.Group(), rn = R(7);
  const tex = (pinta) => { const c = document.createElement('canvas'); c.width = c.height = 64; pinta(c.getContext('2d')); const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; t.magFilter = T.NearestFilter; return t; };
  const madera = tex((x) => { for (let i = 0; i < 64; i += 4) for (let j = 0; j < 64; j += 4) { const v = (rn() - .5) * 18 + (j % 16 === 0 ? -34 : 0) + (j % 16 === 4 ? 14 : 0); x.fillStyle = `rgb(${142 + v},${62 + v * .7},${84 + v * .7})`; x.fillRect(i, j, 4, 4); } });
  const oro = tex((x) => { for (let i = 0; i < 64; i += 8) for (let j = 0; j < 64; j += 8) { const v = (rn() - .5) * 34; x.fillStyle = `rgb(${250 + v},${184 + v},${56 + v})`; x.fillRect(i, j, 8, 8); } });
  const M = new T.MeshStandardMaterial({ map: madera, roughness: .6, emissive: 0xffffff, emissiveMap: madera, emissiveIntensity: .22 }), O = new T.MeshStandardMaterial({ map: oro, roughness: .3, metalness: .45, emissive: 0xffffff, emissiveMap: oro, emissiveIntensity: .3 }), N = new T.MeshStandardMaterial({ color: 0x2a0b2c, roughness: 1 });
  const caja = (p, m, x, y, z, w, h, d) => { const k = new T.Mesh(new T.BoxGeometry(w, h, d), m); k.position.set(x, y, z); k.castShadow = k.receiveShadow = true; p.add(k); return k; };
  const w = 2.5, h = 1.05, d = 1.5, t = .12;
  caja(g, M, 0, -h / 2, d / 2 - t / 2, w, h, t); caja(g, M, 0, -h / 2, -d / 2 + t / 2, w, h, t); caja(g, M, -w / 2 + t / 2, -h / 2, 0, t, h, d); caja(g, M, w / 2 - t / 2, -h / 2, 0, t, h, d); caja(g, N, 0, -.32, 0, w - t, .05, d - t);
  for (const x of [-1, 1]) { for (const z of [-1, 1]) caja(g, O, x * (w / 2 - .08), -h / 2, z * (d / 2 - .08), .24, h + .06, .24); caja(g, O, x * w / 2, -.05, 0, .1, .14, d); caja(g, O, x * w / 2, -h, 0, .1, .14, d); }
  for (const y of [-.05, -h]) caja(g, O, 0, y, d / 2, w, .14, .1);
  caja(g, O, 0, -.2, d / 2 + .07, .46, .54, .14); caja(g, N, 0, -.24, d / 2 + .15, .1, .2, .02);
  const tapa = new T.Group(); tapa.position.set(0, .03, -d / 2); tapa.rotation.x = -1.12; g.add(tapa);
  caja(tapa, M, 0, .16, d / 2, w, .32, d); caja(tapa, M, 0, .37, d / 2, w - .14, .12, d - .24); caja(tapa, N, 0, .0, d / 2, w - .26, .02, d - .26);
  for (const x of [-1, 1]) caja(tapa, O, x * (w / 2 - .08), .22, d / 2, .24, .46, d + .06); caja(tapa, O, 0, .06, d, w, .14, .1); caja(tapa, O, 0, .1, d + .06, .4, .3, .1);
  return g; }
export async function p28(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 8 }); const T = L.THREE;
  const g = cofre(L); g.position.set(0, -.36, -.7); g.rotation.set(.3, -.32, 0); s.add(g);
  const luz = new T.PointLight(0xffb84d, 9, 5); luz.position.set(0, .2, -.6); s.add(luz);
  const l = []; for (let i = 0; i < 13; i++) { const a = 1.25 - i * 2.5 / 12; l.push([-Math.sin(a) * 1.0 + .02, Math.cos(a) * .72 - .18, -1.15 + (i % 3) * .24 + i * .02, -.1, -.25 + (i % 2) * .3, a * .9, .62]); }
  for (let i = 0; i < 8; i++) { const a = 1.0 - i * 2 / 7; l.push([-Math.sin(a) * .8, Math.cos(a) * .4 - .3, -.5 + (i % 2) * .18, -.3, -.25, a * .75, .58]); }
  l.push([-.58, -.36, -.1, -.6, -.3, .24, .56], [.56, -.38, -.14, -.6, -.35, -.2, .56], [-.02, -.28, .06, -.5, -.3, .05, .6], [-1.6, -1.06, .8, -.62, .3, .42, .5], [1.52, -1.08, .85, -.66, -.4, -.26, .5]);
  await varios(L, s, l); chispas(L, s, [[-1.9, 1.0, .3, .14], [1.86, .9, .3, .18], [-2, -.2, .3, .09], [1.96, -.3, .3, .11], [.1, 1.42, .2, .11]]); pinta(); }
export async function skins(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 6.4 }); const k = ['bosque', 'runas', 'reloj', 'cuervo', 'sol', 'dragon', 'segador'];
  for (let i = 0; i < 7; i++) for (const [j, t] of ['espada', 'pico'].entries()) { const o = await L.pieza(`${k[i]}_${t}`); o.scale.setScalar(1.5); o.position.set((i - 3) * .8, j ? -.78 : .78, 0); o.rotation.set(0, -.5, 0); s.add(o); } pinta(); }
/** La portada, en tres capas: los cupones del fondo, las armas y los cupones de delante. */
export async function portada(L, q) { const capa = q.get('capa'), { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 9, luz: capa === 'armas' ? 1.3 : .92, fov: 30 });
  const T = L.THREE;
  if (capa === 'armas') {
    const l = [['segador_pico', -1.72, .18, -1.1, -.2, -.55, .62, 3.1], ['sol_pico', 1.82, .3, -1.2, -.2, -.5, -.6, 3.1], ['bosque_espada', -1.05, .5, -.8, -.1, -.6, .36, 3.0], ['segador_espada', 1.12, .55, -.75, -.1, -.6, -.36, 3.1], ['dragon_espada', .02, .2, .2, -.12, -.62, 0, 4.0]];
    for (const [k, x, y, z, a, b, g, e] of l) { const o = await L.pieza(k), f = new T.Group(); o.rotation.y = b; f.add(o); f.rotation.set(a, 0, g); f.position.set(x, y, z); f.scale.setScalar(e); s.add(f); }
  } else if (capa === 'fondo') await varios(L, s, [[-2.7, 1.35, -2, .5, .6, .5, .62], [2.75, 1.5, -2, -.5, -.7, -.4, .62], [-1.0, 2.05, -2.4, .7, -.4, -.3, .55], [1.5, 2.1, -2.6, -.6, .5, .35, .5], [-2.75, -.5, -1.6, -.4, .7, -.3, .6], [2.75, -.3, -1.6, .5, -.6, .35, .6]]);
  else await varios(L, s, [[-1.5, -1.12, 1.1, -.3, -.3, .28, .92], [1.48, -1.02, 1.2, -.4, -.45, -.24, .92], [.02, -1.26, 1.9, -.5, -.12, .06, .9], [-2.2, -.05, .8, .35, .6, -.5, .56], [2.24, .2, .8, -.5, -.55, .5, .54]]);
  pinta(); }
/** Una pieza sola. */
export async function sola(L, q) { const { s, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 6, luz: 1.45, fov: 20 }); const o = await L.pieza(q.get('k')), t = o.userData.tam, f = new L.THREE.Group(); o.rotation.y = +(q.get('ry') || -.55); f.add(o); f.rotation.set(-.12, 0, +(q.get('rz') || -.5)); f.scale.setScalar(+(q.get('t') || 2.0)); s.add(f); pinta(); }

/** Instrumentos y juguetes, en fila. */
export async function fila(L, q) { const { s, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 8, luz: 1.4, fov: 16 }); const T = L.THREE, l = q.get('k').split(',');
  for (const [i, x] of l.entries()) { const [k, e = 1.5, rz = 0, y = 0, ry = -.55] = x.split(':'), o = await L.pieza(k), f = new T.Group(); o.rotation.y = +ry; f.add(o); f.rotation.set(.1, 0, +rz); f.scale.setScalar(+e); f.position.set((i - (l.length - 1) / 2) * +(q.get('paso') || 1.2), +y, i % 2 ? .3 : 0); s.add(f); } pinta(); }
