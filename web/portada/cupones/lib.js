import * as THREE from 'three';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
export { THREE };
const carga = (q) => fetch(q).then((r) => r.json());
const cache = {};
export async function pieza(clave) {
  const m = await (cache[clave] ||= carga(`/juego/models/item/arma/${clave}.json`));
  const porTex = {};
  for (const e of m.elements) {
    const [x1, y1, z1] = e.from, [x2, y2, z2] = e.to;
    let giro = null;
    if (e.rotation) {
      const r = e.rotation, o = new THREE.Vector3(...r.origin), M = new THREE.Matrix4();
      if (r.axis) M.makeRotationAxis(new THREE.Vector3(+(r.axis === 'x'), +(r.axis === 'y'), +(r.axis === 'z')), r.angle * Math.PI / 180);
      else M.makeRotationFromEuler(new THREE.Euler((r.x || 0) * Math.PI / 180, (r.y || 0) * Math.PI / 180, (r.z || 0) * Math.PI / 180, 'ZYX'));
      giro = (p) => p.sub(o).applyMatrix4(M).add(o);
    }
    const C = {
      north: [[x2, y2, z1], [x1, y2, z1], [x1, y1, z1], [x2, y1, z1]], south: [[x1, y2, z2], [x2, y2, z2], [x2, y1, z2], [x1, y1, z2]],
      west: [[x1, y2, z1], [x1, y2, z2], [x1, y1, z2], [x1, y1, z1]], east: [[x2, y2, z2], [x2, y2, z1], [x2, y1, z1], [x2, y1, z2]],
      up: [[x1, y2, z1], [x2, y2, z1], [x2, y2, z2], [x1, y2, z2]], down: [[x1, y1, z2], [x2, y1, z2], [x2, y1, z1], [x1, y1, z1]],
    };
    for (const [d, f] of Object.entries(e.faces)) {
      let t = f.texture; while (t[0] === '#') t = m.textures[t.slice(1)];
      const g = (porTex[t] ||= { p: [], n: [], u: [], i: [] }), b = g.p.length / 3;
      const N = { north: [0, 0, -1], south: [0, 0, 1], west: [-1, 0, 0], east: [1, 0, 0], up: [0, 1, 0], down: [0, -1, 0] }[d];
      let uv = [[f.uv[0], f.uv[1]], [f.uv[2], f.uv[1]], [f.uv[2], f.uv[3]], [f.uv[0], f.uv[3]]];
      for (let k = 0; k < (f.rotation || 0) / 90; k++) uv = [uv[3], uv[0], uv[1], uv[2]];
      C[d].forEach((c, k) => {
        const v = new THREE.Vector3(...c); if (giro) giro(v);
        g.p.push(v.x - 8, v.y - 8, v.z - 8); g.n.push(...N); g.u.push(uv[k][0] / 16, 1 - uv[k][1] / 16);
      });
      g.i.push(b, b + 3, b + 2, b, b + 2, b + 1);
    }
  }
  const o = new THREE.Group();
  for (const [t, g] of Object.entries(porTex)) {
    const tx = await new THREE.TextureLoader().loadAsync(`/juego/textures/${t.split(':')[1]}.png`);
    if (tx.image.height > tx.image.width * 0 + 0) { /* las animadas no se usan aquí */ }
    tx.colorSpace = THREE.SRGBColorSpace; tx.magFilter = tx.minFilter = THREE.NearestFilter; tx.generateMipmaps = false;
    const q = new THREE.BufferGeometry();
    q.setAttribute('position', new THREE.Float32BufferAttribute(g.p, 3)); q.setAttribute('normal', new THREE.Float32BufferAttribute(g.n, 3)); q.setAttribute('uv', new THREE.Float32BufferAttribute(g.u, 2)); q.setIndex(g.i);
    const me = new THREE.Mesh(q, new THREE.MeshStandardMaterial({ map: tx, alphaTest: 0.5, roughness: .5, metalness: .05, emissive: 0xffffff, emissiveMap: tx, emissiveIntensity: .3 }));
    me.castShadow = me.receiveShadow = true; o.add(me);
  }
  // Centrada en su bulto y con un alto de 1
  const caja = new THREE.Box3().setFromObject(o), c = caja.getCenter(new THREE.Vector3()), tam = caja.getSize(new THREE.Vector3());
  o.children.forEach((k) => k.position.sub(c));
  const f = new THREE.Group(); f.add(o); o.scale.setScalar(1 / Math.max(tam.x, tam.y, tam.z)); f.userData.tam = tam;
  return f;
}

// --- El cupón ---------------------------------------------------------------------------------------------
export const W = 2, H = 1.08, CORTE = 0.5; // CORTE: donde empieza el resguardo
export function silueta(m = 0) {
  const s = new THREE.Shape(), w = W / 2 - m, h = H / 2 - m, r = Math.max(.02, .11 - m * .7), n = .115 + m, q = Math.asin(m / n), x = n * Math.cos(q), P = Math.PI;
  s.moveTo(-w + r, -h); s.lineTo(CORTE - x, -h); s.absarc(CORTE, -H / 2, n, P - q, q, true); s.lineTo(w - r, -h);
  s.absarc(w - r, -h + r, r, -P / 2, 0, false); s.lineTo(w, h - r); s.absarc(w - r, h - r, r, 0, P / 2, false);
  s.lineTo(CORTE + x, h); s.absarc(CORTE, H / 2, n, -q, -P + q, true); s.lineTo(-w + r, h);
  s.absarc(-w + r, h - r, r, P / 2, P, false); s.lineTo(-w, -h + r); s.absarc(-w + r, -h + r, r, P, P * 1.5, false);
  return s;
}
const PX = 1024; // puntos por unidad
export function lienzo() { const c = document.createElement('canvas'); c.width = W * PX; c.height = H * PX; const x = c.getContext('2d'); x.scale(PX, -PX); x.translate(W / 2, -H / 2); return [c, x]; }
export function camino(x, s) { x.beginPath(); s.getPoints(40).forEach((p, i) => (i ? x.lineTo(p.x, p.y) : x.moveTo(p.x, p.y))); x.closePath(); }
export const CORONA = [[-1, .46], [-.52, -.06], [0, .84], [.52, -.06], [1, .46], [.76, -.5], [-.76, -.5]];
function corona(x, cx, cy, e, base = true) {
  x.beginPath(); CORONA.forEach(([a, b], i) => (i ? x.lineTo(cx + a * e, cy + b * e) : x.moveTo(cx + a * e, cy + b * e))); x.closePath();
  x.lineJoin = 'round'; x.lineWidth = e * .16; x.fill(); x.stroke();
  for (const [a, b] of [[-1, .56], [0, .96], [1, .56]]) { x.beginPath(); x.arc(cx + a * e, cy + b * e, e * .17, 0, 7); x.fill(); }
  if (base) { x.beginPath(); x.roundRect(cx - .84 * e, cy - .92 * e, 1.68 * e, .24 * e, .08 * e); x.fill(); }
}
function estrella(x, cx, cy, r, k = .42, n = 5) { x.beginPath(); for (let i = 0; i < n * 2; i++) { const a = Math.PI / 2 + i * Math.PI / n, q = i % 2 ? r * k : r; x.lineTo(cx + q * Math.cos(a), cy + q * Math.sin(a)); } x.closePath(); }
const degradado = (x, a, b, ...c) => { const g = x.createLinearGradient(...a, ...b); c.forEach(([k, v]) => g.addColorStop(k, v)); return g; };
export const ORO = [[0, '#fff3b8'], [.35, '#ffd24a'], [.62, '#f0a21c'], [1, '#c26a0a']];

export async function texturas() {
  await new FontFace('Jaro', 'url(/letras/jaro.woff2)').load().then((f) => document.fonts.add(f));
  const h = H / 2, w = W / 2, [cc, x] = lienzo(), [cm, y] = lienzo(), [cb, z] = lienzo();
  // Color
  x.fillStyle = degradado(x, [-w, h], [CORTE, -h], [0, '#ff5fa2'], [.38, '#ec1f78'], [.72, '#a81fbf'], [1, '#5d1ad6']); x.fillRect(-w, -h, CORTE + w, H);
  x.fillStyle = degradado(x, [CORTE, h], [w, -h], ...ORO); x.fillRect(CORTE, -h, w - CORTE, H);
  y.fillStyle = 'rgb(0,84,10)'; y.fillRect(-w, -h, W, H); // verde: aspereza; azul: metal
  z.fillStyle = '#808080'; z.fillRect(-w, -h, W, H);
  const cx = -.25, cy = -.03;
  // Rayos y guilloché
  x.save(); x.beginPath(); x.rect(-w, -h, CORTE + w, H); x.clip();
  for (let i = 0; i < 24; i += 2) { const a = i * Math.PI / 12, b = a + Math.PI / 12; x.beginPath(); x.moveTo(cx, cy); x.lineTo(cx + 2 * Math.cos(a), cy + 2 * Math.sin(a)); x.lineTo(cx + 2 * Math.cos(b), cy + 2 * Math.sin(b)); x.closePath(); const g = x.createRadialGradient(cx, cy, .1, cx, cy, .9); g.addColorStop(0, '#ffffff40'); g.addColorStop(1, '#ffffff08'); x.fillStyle = g; x.fill(); }
  x.lineWidth = .0028; x.strokeStyle = '#ffffff2e';
  for (let k = 0; k < 26; k++) { x.beginPath(); for (let t = 0; t <= 200; t++) { const a = t * Math.PI / 100, r = .46 + .035 * Math.sin(a * 12 + k * .24) + k * .012; x.lineTo(cx + r * 1.18 * Math.cos(a), cy + r * .92 * Math.sin(a)); } x.stroke(); }
  const luz = x.createRadialGradient(cx, cy + .05, 0, cx, cy, .52); luz.addColorStop(0, '#ffd1ec99'); luz.addColorStop(1, '#ffd1ec00'); x.fillStyle = luz; x.fillRect(-w, -h, W, H);
  x.restore();
  // Marco doble de oro
  const oro = (f) => { for (const [q, c] of [[x, null], [y, 'rgb(0,70,120)'], [z, '#ffffff']]) { q.save(); q.fillStyle = q.strokeStyle = c || degradado(x, [0, h], [0, -h], ...ORO); f(q, c === null); q.restore(); } };
  oro((q) => { q.lineWidth = .05; camino(q, silueta(.0)); q.stroke(); q.save(); q.beginPath(); q.rect(-w, -h, CORTE + w - .06, H); q.clip(); q.lineWidth = .014; camino(q, silueta(.075)); q.stroke(); q.restore(); });
  // La línea de corte
  for (let v = -h + .19; v < h - .12; v += .092) { x.fillStyle = '#5a0f3c'; x.beginPath(); x.roundRect(CORTE - .013, v, .026, .05, .012); x.fill(); z.fillStyle = '#202020'; z.beginPath(); z.roundRect(CORTE - .013, v, .026, .05, .012); z.fill(); }
  // La corona
  x.save(); x.shadowColor = '#3a0540cc'; x.shadowBlur = 40; x.shadowOffsetY = 18; x.fillStyle = x.strokeStyle = '#8a1450'; corona(x, cx, cy, .275); x.restore();
  oro((q, color) => { if (color) { q.fillStyle = q.strokeStyle = degradado(x, [0, cy + .3], [0, cy - .28], ...ORO); } corona(q, cx, cy, .262); });
  x.fillStyle = '#ffffff70'; x.beginPath(); [[-.76, .3], [-.5, .06], [0, .72], [0, .52], [-.48, -.16]].forEach(([a, b]) => x.lineTo(cx + a * .262, cy + b * .262)); x.fill();
  for (const [a, b, c, t] of [[0, -.16, '#e5195f', .13], [-.5, -.26, '#5fd0ff', .085], [.5, -.26, '#5fd0ff', .085]]) { x.fillStyle = '#7a3a05'; x.beginPath(); x.arc(cx + a * .262, cy + b * .262, (t + .035) * .262, 0, 7); x.fill(); x.fillStyle = c; x.beginPath(); x.arc(cx + a * .262, cy + b * .262, t * .262, 0, 7); x.fill(); x.fillStyle = '#ffffffcc'; x.beginPath(); x.arc(cx + (a - .03) * .262, cy + (b + .04) * .262, t * .09, 0, 7); x.fill(); }
  // Estrellas
  for (const [a, b, r] of [[-.82, .3, .045], [-.82, -.33, .032], [.28, .33, .034], [.3, -.32, .045], [-.68, .02, .024], [.2, .02, .024]]) oro((q, c) => { if (c) q.fillStyle = '#ffe48a'; estrella(q, a, b, r, .38, 4); q.fill(); });
  // El resguardo
  x.save(); x.translate((CORTE + w) / 2 + .005, 0); x.rotate(-Math.PI / 2); x.scale(1, -1); x.fillStyle = '#7a1048'; x.font = '.235px Jaro'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.letterSpacing = '.012px'; x.fillText('CUPÓN', 0, .012); x.restore();
  z.save(); z.translate((CORTE + w) / 2 + .005, 0); z.rotate(-Math.PI / 2); z.scale(1, -1); z.fillStyle = '#303030'; z.font = '.235px Jaro'; z.textAlign = 'center'; z.textBaseline = 'middle'; z.letterSpacing = '.012px'; z.fillText('CUPÓN', 0, .012); z.restore();
  y.fillStyle = 'rgb(0,84,110)'; y.globalCompositeOperation = 'lighten'; y.fillRect(CORTE, -h, w - CORTE, H);
  const T = (c, color) => { const t = new THREE.CanvasTexture(c); if (color) t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8; t.repeat.set(1 / W, 1 / H); t.offset.set(.5, .5); t.wrapS = t.wrapT = THREE.ClampToEdgeWrapping; return t; };
  return { map: T(cc, true), roughnessMap: T(cm), bumpMap: T(cb), lienzo: cc };
}
let tx;
export async function cupon() {
  tx ||= await texturas();
  const g = new THREE.ExtrudeGeometry(silueta(.012), { depth: .03, bevelEnabled: true, bevelThickness: .012, bevelSize: .012, bevelSegments: 4, curveSegments: 24 });
  g.translate(0, 0, -.015);
  const cara = new THREE.MeshPhysicalMaterial({ map: tx.map, roughnessMap: tx.roughnessMap, metalnessMap: tx.roughnessMap, bumpMap: tx.bumpMap, bumpScale: 2.2, roughness: 1, metalness: 1, clearcoat: .22, clearcoatRoughness: .3, iridescence: .35, iridescenceIOR: 1.6, iridescenceThicknessRange: [180, 420], emissive: 0xffffff, emissiveMap: tx.map, emissiveIntensity: .1 });
  const canto = new THREE.MeshStandardMaterial({ color: 0xffc24a, metalness: .9, roughness: .3, emissive: 0x7a3d00, emissiveIntensity: .35 });
  const m = new THREE.Mesh(g, [cara, canto]); m.castShadow = m.receiveShadow = true;
  return m;
}

export function escena(w, h, { fov = 26, z = 8, luz = 1, exp = 1 } = {}) {
  const r = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true }); r.setSize(w, h); r.setPixelRatio(1); r.setClearColor(0, 0);
  r.toneMapping = THREE.NeutralToneMapping; r.toneMappingExposure = exp; r.shadowMap.enabled = true; r.shadowMap.type = THREE.PCFShadowMap;
  document.body.append(r.domElement);
  const s = new THREE.Scene(), pm = new THREE.PMREMGenerator(r); s.environment = pm.fromScene(new RoomEnvironment(), .03).texture; s.environmentIntensity = .5 * luz;
  const c = new THREE.PerspectiveCamera(fov, w / h, .1, 100); c.position.z = z;
  const l = (color, i, x, y, k, sombra) => { const d = new THREE.DirectionalLight(color, i * luz); d.position.set(x, y, k); if (sombra) { d.castShadow = true; d.shadow.mapSize.set(2048, 2048); d.shadow.radius = 5; d.shadow.bias = -.0006; d.shadow.normalBias = .012; const q = d.shadow.camera; q.left = q.bottom = -4; q.right = q.top = 4; } s.add(d); return d; };
  l(0xfff4e6, 2.5, 3, 6, 7, true); l(0xff5cc0, 2.2, -7, 1, -3); l(0x7a8bff, 2.2, 7, -1, -4);
  return { r, s, c, pinta: () => r.render(s, c) };
}
/** El tamaño a lo alto, en unidades, de lo que se ve a esa distancia. */
export const alto = (c, z = 0) => 2 * Math.tan(c.fov * Math.PI / 360) * (c.position.z - z);
