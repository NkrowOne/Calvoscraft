const R = (s) => () => (s = (s * 16807) % 2147483647) / 2147483647;
export async function textura(L) { const t = await L.texturas(); t.lienzo.style.width = '100%'; document.body.append(t.lienzo); }
async function varios(L, s, lista) { for (const [x, y, z, rx, ry, rz, e = 1] of lista) { const t = await L.cupon(); t.position.set(x, y, z); t.rotation.set(rx, ry, rz); t.scale.setScalar(e); s.add(t); } }
function chispas(L, s, lista) { const T = L.THREE, f = new T.Shape(); for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, r = i % 2 ? .2 : 1; f[i ? 'lineTo' : 'moveTo'](r * Math.cos(a), r * Math.sin(a)); } const g = new T.ShapeGeometry(f); for (const [x, y, z, e, c = 0xffe9a8] of lista) { const m = new T.Mesh(g, new T.MeshBasicMaterial({ color: c, toneMapped: false })); m.position.set(x, y, z); m.scale.setScalar(e); s.add(m); } }

export async function p1(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  await varios(L, s, [[0, 0, 0, -.16, -.38, .2, 1.18]]); chispas(L, s, [[-1.3, .8, .3, .16], [1.28, .62, .3, .1], [-1.16, -.72, .3, .09], [1.2, -.78, .3, .14]]); pinta(); }
export async function p5(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  const l = []; for (let i = 0; i < 5; i++) { const a = .92 - i * .33; l.push([-Math.sin(a) * .98, Math.cos(a) * .98 - .92, -.55 + i * .2, -.1, -.18, a + .06, .92]); } await varios(L, s, l);
  chispas(L, s, [[-1.62, .86, .3, .13], [1.55, .78, .3, .17], [-1.7, -.5, .3, .08], [1.66, -.62, .3, .1]]); pinta(); }
export async function p11(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 7 });
  const l = []; for (let i = 0; i < 6; i++) { const a = 1.2 - i * .44; l.push([-Math.sin(a) * 1.36, Math.cos(a) * 1.22 - .66, -1.5 + i * .13, -.06, -.12, a, .8]); }
  for (let i = 0; i < 4; i++) { const a = .8 - i * .42; l.push([-Math.sin(a) * .86, Math.cos(a) * .86 - .86, -.4 + i * .17, -.08, -.14, a, .86]); } l.push([0, -.42, .75, -.12, -.2, .1, .92]);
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
export async function p24(L, q) { const { s, c, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 8 }); const T = L.THREE;
  const g = cofre(L); g.position.set(0, -.36, -.7); g.rotation.set(.3, -.32, 0); s.add(g);
  const luz = new T.PointLight(0xffb84d, 9, 5); luz.position.set(0, .2, -.6); s.add(luz);
  const l = []; for (let i = 0; i < 13; i++) { const a = 1.25 - i * 2.5 / 12; l.push([-Math.sin(a) * 1.0 + .02, Math.cos(a) * .72 - .18, -1.15 + (i % 3) * .24 + i * .02, -.1, -.25 + (i % 2) * .3, a * .9, .62]); }
  for (let i = 0; i < 8; i++) { const a = 1.0 - i * 2 / 7; l.push([-Math.sin(a) * .8, Math.cos(a) * .4 - .3, -.5 + (i % 2) * .18, -.3, -.25, a * .75, .58]); }
  l.push([-.58, -.36, -.1, -.6, -.3, .24, .56], [.56, -.38, -.14, -.6, -.35, -.2, .56], [-.02, -.28, .06, -.5, -.3, .05, .6], [-1.6, -1.06, .8, -.62, .3, .42, .5], [1.52, -1.08, .85, -.66, -.4, -.26, .5]);
  await varios(L, s, l); chispas(L, s, [[-1.9, 1.0, .3, .14], [1.86, .9, .3, .18], [-2, -.2, .3, .09], [1.96, -.3, .3, .11], [.1, 1.42, .2, .11]]); pinta(); }
/** Un cofre rebosante, para juntar varios. */
async function lleno(L, semilla, brillo = 7) { const T = L.THREE, g = new T.Group(), rn = R(semilla), k = cofre(L); g.add(k); const luz = new T.PointLight(0xffb84d, brillo, 4); luz.position.set(0, .5, .1); g.add(luz); const l = [];
  for (let f = 0; f < 3; f++) for (let i = 0; i < 9 - f * 2; i++) { const n = 9 - f * 2, a = (1 - 2 * i / (n - 1)) * (1.2 - f * .2); l.push([-Math.sin(a) * (1.02 - f * .16), .12 + Math.cos(a) * (.86 - f * .3) + (rn() - .5) * .08, -.42 + f * .36 + i * .015, -.12 - f * .12, (rn() - .5) * .5, a * .85, .66 - f * .02]); }
  l.push([-.62, .02, .62, -.7, -.2, .28, .56], [.62, .0, .64, -.7, -.25, -.24, .56], [0, .1, .72, -.55, -.1, .05, .6]); await varios(L, g, l); return g; }
/** La corona del cupón, de oro y con piedras. */
function corona(L) { const T = L.THREE, g = new T.Group(), O = new T.MeshStandardMaterial({ color: 0xffc23a, roughness: .25, metalness: .55, emissive: 0xc87a08, emissiveIntensity: .45 }), O2 = new T.MeshStandardMaterial({ color: 0xffe08a, roughness: .25, metalness: .4, emissive: 0xd08a10, emissiveIntensity: .4 });
  const caja = (m, x, y, z, w, h, d) => { const k = new T.Mesh(new T.BoxGeometry(w, h, d), m); k.position.set(x, y, z); k.castShadow = true; g.add(k); }, joya = (c) => new T.MeshStandardMaterial({ color: c, roughness: .1, emissive: c, emissiveIntensity: .55 });
  const n = 5, w = 2, u = w / n; for (const q of [-1, 1]) { caja(O, 0, 0, q * (w / 2 - .1), w, .5, .2); caja(O, q * (w / 2 - .1), 0, 0, .2, .5, w - .4); caja(O2, 0, -.26, q * (w / 2 - .08), w + .1, .12, .26); caja(O2, q * (w / 2 - .08), -.26, 0, .26, .12, w); }
  for (const q of [-1, 1]) for (let i = 0; i < n; i++) { const x = (i - 2) * u, alto = i % 2 ? .16 : i === 2 ? .95 : .7; for (const [a, b] of [[x, q * (w / 2 - .1)], [q * (w / 2 - .1), x]]) { const f = a !== x; caja(O, a, .25 + alto / 2, b, f ? .2 : u * .92, alto, f ? u * .92 : .2); if (i % 2 === 0) { caja(O, a, .25 + alto + .1, b, f ? .2 : u * .5, .22, f ? u * .5 : .2); caja(joya(i === 2 ? 0xff3d9a : 0x8f5bff), a, .25 + alto + .3, b, .24, .24, .24); } } }
  for (const [x, c] of [[-.62, 0x37d3ff], [0, 0xff3d9a], [.62, 0x37d3ff]]) for (const q of [-1, 1]) { caja(joya(c), x, .02, q * w / 2, .26, .26, .08); caja(joya(c), q * w / 2, .02, x, .08, .26, .26); } return g; }
export async function p80(L, q) { const { s, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 9 });
  for (const [x, y, z, ry, e, n] of [[-1.02, .06, -1.5, .34, .8, 5], [1.06, .1, -1.6, -.46, .8, 11], [.02, -.42, .2, -.2, .92, 23]]) { const g = await lleno(L, n); g.position.set(x, y, z); g.rotation.set(.3, ry, 0); g.scale.setScalar(e); s.add(g); }
  await varios(L, s, [[-1.75, -1.18, 1.3, -.7, .3, .42, .5], [1.72, -1.2, 1.3, -.7, -.4, -.3, .5], [-2.0, .98, .2, .3, .5, .5, .42], [2.02, 1.02, .2, -.3, -.5, -.4, .42]]);
  chispas(L, s, [[-2.2, .3, 1, .13], [2.2, .2, 1, .16], [-1.2, 1.62, 1, .1], [1.2, 1.64, 1, .12], [0, 1.5, 1, .15]]); pinta(); }
export async function p140(L, q) { const { s, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 11, luz: .86 });
  for (const [x, y, z, ry, e, n] of [[-1.75, .02, -1.6, .5, .82, 5], [1.8, .02, -1.6, -.3, .82, 11], [-1.18, -.62, .3, .3, .8, 17], [1.2, -.62, .3, -.45, .8, 29], [.02, .16, -.9, -.1, 1.0, 23]]) { const g = await lleno(L, n, 2.2); g.position.set(x, y, z); g.rotation.set(.3, ry, 0); g.scale.setScalar(e); s.add(g); }
  s.position.y = -.2;
  const c = corona(L); c.position.set(.02, 1.62, .1); c.rotation.set(.32, -.5, .06); c.scale.setScalar(.52); s.add(c);
  await varios(L, s, [[-2.5, -1.2, 1.2, -.7, .3, .42, .5], [2.5, -1.22, 1.2, -.7, -.4, -.3, .5], [0, -1.32, 1.7, -.7, -.1, .1, .54], [-2.7, 1.1, .2, .3, .5, .5, .46], [2.75, 1.1, .2, -.3, -.5, -.4, .46], [-1.5, 1.72, -.6, .5, -.4, -.3, .38], [1.6, 1.76, -.6, -.5, .4, .35, .38]]);
  chispas(L, s, [[-3, .2, 1, .13], [3, .1, 1, .16], [-.95, 1.9, 1, .1], [1.0, 1.9, 1, .13], [-2.1, 1.7, 1, .08], [2.2, 1.6, 1, .09]]); pinta(); }

/** Una parcela en miniatura, hecha de bloques. @param que lo que hay en cada una */
function terreno(L, lado, pon) { const T = L.THREE, g = new T.Group(), rn = R(lado * 7 + 3), hay = new Map(), pares = {};
  const COLOR = { cesped: [104, 178, 74], tierra: [128, 88, 58], camino: [206, 188, 150], tronco: [104, 74, 48], tabla: [216, 178, 122], viga: [120, 72, 50], teja: [196, 62, 74], teja2: [66, 92, 178], hoja: [70, 148, 66], cerezo: [246, 158, 200], piedra: [150, 156, 170], muro: [240, 232, 216], cristal: [150, 220, 246], agua: [58, 150, 226], valla: [150, 104, 66], flor: [250, 88, 120], flor2: [255, 214, 84], luz: [255, 226, 130], oro: [250, 194, 70] };
  const mat = (k) => { const c = document.createElement('canvas'); c.width = c.height = 8; const x = c.getContext('2d'), v0 = COLOR[k]; for (let i = 0; i < 8; i++) for (let j = 0; j < 8; j++) { const v = (rn() - .5) * (k === 'cristal' || k === 'luz' ? 8 : 26) + (['tabla', 'viga', 'teja', 'teja2'].includes(k) && j % 4 === 0 ? -26 : 0) + (k === 'piedra' && (j % 4 === 0 || (i + (j >> 2) * 4) % 8 === 0) ? -20 : 0); x.fillStyle = `rgb(${v0.map((n) => Math.max(0, Math.min(255, n + v))).join()})`; x.fillRect(i, j, 1, 1); }
    const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; t.magFilter = T.NearestFilter; const b = k === 'luz' ? .9 : k === 'cristal' || k === 'agua' ? .4 : .16; return new T.MeshStandardMaterial({ map: t, roughness: k === 'agua' || k === 'cristal' ? .2 : .9, emissive: 0xffffff, emissiveMap: t, emissiveIntensity: b }); };
  const b = (k, x, y, z, w = 1, h = 1, d = 1) => (pares[k] ||= []).push([x, y, z, w, h, d]);
  for (let x = 0; x < lado; x++) for (let z = 0; z < lado; z++) hay.set(`${x},${z}`, 'cesped');
  pon({ b, suelo: (k, x, z) => hay.set(`${x},${z}`, k), rn, arbol: (x, z, h, k) => { for (let y = 1; y <= h; y++) b('tronco', x, y, z, .8, 1, .8); for (let i = -2; i <= 2; i++) for (let j = 0; j < 3; j++) for (let m = -2; m <= 2; m++) if (Math.abs(i) + Math.abs(m) + j * 1.2 < 4 && !(Math.abs(i) === 2 && Math.abs(m) === 2)) b(k, x + i, h + j, z + m); } });
  for (const [k, que] of hay) { const [x, z] = k.split(',').map(Number); b(que, x, que === 'agua' ? -.15 : 0, z, 1, que === 'agua' ? .7 : 1, 1); if (x === 0 || z === lado - 1 || x === lado - 1 || z === 0) { b('tierra', x, -1, z); if (rn() > .45) b(rn() > .5 ? 'tierra' : 'piedra', x, -2, z); } else b('tierra', x, -1, z); }
  const o = new T.Object3D(); for (const [k, l] of Object.entries(pares)) { const m = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), mat(k), l.length); m.castShadow = m.receiveShadow = true; l.forEach(([x, y, z, w, h, d], i) => { o.position.set(x - (lado - 1) / 2, y, z - (lado - 1) / 2); o.scale.set(w, h, d); o.updateMatrix(); m.setMatrixAt(i, o.matrix); }); g.add(m); }
  return g; }
function casa({ b }, x0, z0, w, d, h, teja, muro = 'muro') { for (let y = 1; y <= h; y++) for (let x = 0; x < w; x++) for (let z = 0; z < d; z++) { if (x && z && x < w - 1 && z < d - 1) continue; const esquina = (x === 0 || x === w - 1) && (z === 0 || z === d - 1), alto = (y - 1) % 4, frente = z === d - 1 || x === w - 1, puerta = z === d - 1 && x === (w >> 1) && y <= 2; const ventana = frente && !esquina && (alto === 1 || alto === 2) && ((z === d - 1 ? x : z) % 2 === 1) && !(z === d - 1 && Math.abs(x - (w >> 1)) < 1); b(puerta ? 'viga' : esquina || y % 4 === 0 ? 'viga' : ventana ? (y > 4 ? 'luz' : 'cristal') : y === 1 ? 'piedra' : muro, x0 + x, y, z0 + z); }
  for (let k = 0; k <= Math.ceil(d / 2); k++) for (let x = -1; x <= w; x++) { for (const z of [k - 1, d - k]) b(teja, x0 + x, h + 1 + k * .8, z0 + z, 1, .85, 1.02); if (x === 0 || x === w - 1) for (let z = k; z < d - k; z++) b(muro, x0 + x, h + 1 + k * .8, z0 + z, .96, .8, 1); } }
const MEDIANA = (p) => { const { b, suelo, arbol, rn } = p; casa(p, 2, 2, 7, 5, 4, 'teja'); for (let z = 7; z < 13; z++) suelo('camino', 5, z); b('piedra', 7, 7.6, 3, 1, 2.6, 1); arbol(10.5, 9, 4, 'cerezo'); for (let i = 0; i < 13; i++) { if (i !== 5) { b('valla', i, .95, 12.3, .28, .9, .28); b('valla', i, 1.05, 12.3, 1, .18, .14); } b('valla', 12.3, .95, i, .28, .9, .28); b('valla', 12.3, 1.05, i, .14, .18, 1); } for (const [x, z, k] of [[2, 9, 'flor'], [3, 10, 'flor2'], [1, 10, 'flor2'], [3, 8, 'flor'], [7, 10, 'flor'], [8, 11, 'flor2']]) { b('hoja', x, .8, z, .2, .6, .2); b(k, x, 1.15, z, .5, .4, .5); } for (const x of [4, 6]) { b('viga', x, 1, 11, .3, 1.4, .3); b('luz', x, 1.9, 11, .6, .6, .6); } };
const GRANDE = (p) => { const { b, suelo, arbol } = p; casa(p, 2, 2, 9, 6, 8, 'teja2'); casa(p, 11, 2, 5, 5, 12, 'teja2', 'piedra'); for (let z = 8; z < 19; z++) for (const x of [6, 7]) suelo('camino', x, z); for (let x = 10; x < 17; x++) for (let z = 11; z < 16; z++) suelo(x === 10 || x === 16 || z === 11 || z === 15 ? 'piedra' : 'agua', x, z); b('piedra', 13, .8, 13, .8, 2.2, .8); b('oro', 13, 2.2, 13, 1, .5, 1);
  arbol(2.5, 11, 5, 'cerezo'); arbol(2.5, 16, 4, 'hoja'); for (let i = 0; i < 19; i++) { if (i !== 6 && i !== 7) { b('piedra', i, .9, 18, .9, 1, .5); if (i % 3 === 0) b('piedra', i, 1.6, 18, .7, .9, .7); } b('piedra', 18, .9, i, .5, 1, .9); if (i % 3 === 0) b('piedra', 18, 1.6, i, .7, .9, .7); } for (const x of [5, 8]) { b('viga', x, 1.4, 17.9, .5, 2.6, .5); b('luz', x, 3, 17.9, .9, .9, .9); } for (const [x, z, k] of [[4, 9, 'flor'], [9, 9, 'flor2'], [10, 9, 'flor'], [5, 14, 'flor2'], [9, 16, 'flor'], [4, 13, 'flor']]) { b('hoja', x, .8, z, .2, .6, .2); b(k, x, 1.15, z, .5, .4, .5); } };
export async function parcela(L, q) { const { s, pinta } = L.escena(+q.get('w'), +q.get('h'), { z: 9, luz: 1.02, fov: 18 }), T = L.THREE;
  for (const [cual, x, y, e] of q.get('k').split(',').map((v) => v.split(':'))) { const g = terreno(L, cual === 'grande' ? 19 : 13, cual === 'grande' ? GRANDE : MEDIANA), f = new T.Group(); g.position.y = cual === 'grande' ? -5 : -3; f.add(g); f.scale.setScalar(+e); f.rotation.set(.5, -.62, 0); f.position.set(+x, +y, 0); s.add(f); } pinta(); }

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
