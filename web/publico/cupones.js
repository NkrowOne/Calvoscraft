'use strict';
const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;

// --- El importe ----------------------------------------------------------------------------------------------
const tienda = document.querySelector('.tienda');
if (tienda) {
  const sueltos = tienda.elements.sueltos, suelto = sueltos.closest('.paquete');
  const euros = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' });
  const poner = () => {
    const n = Math.min(sueltos.max, Math.max(1, Math.floor(sueltos.value) || 1)), precio = suelto.querySelector('.precio');
    const [enteros, resto] = euros.format((n * precio.dataset.centimos) / 100).split(/(?=,)/);
    precio.querySelector('b').textContent = enteros;
    precio.querySelector('small').textContent = resto;
    suelto.querySelector('[data-suma="-1"]').disabled = n <= 1;
    suelto.querySelector('[data-suma="1"]').disabled = n >= sueltos.max;
    const elegido = tienda.querySelector('.paquete:has(:checked) .precio'), [cifra, moneda] = (elegido?.textContent || '').trim().split(/(?=\s)/);
    tienda.querySelector('.paga').textContent = elegido ? 'Pagar' : 'Elige un paquete';
    document.getElementById('total').innerHTML = elegido ? `${cifra}<small>${moneda}</small>` : '';
    return n;
  };
  const elegirSueltos = () => {
    suelto.querySelector('[type=radio]').checked = true;
    poner();
  };
  tienda.addEventListener('change', (e) => {
    if (e.target === sueltos) sueltos.value = poner();
    poner();
  });
  sueltos.addEventListener('input', elegirSueltos);
  sueltos.addEventListener('focus', elegirSueltos);
  for (const b of suelto.querySelectorAll('[data-suma]')) {
    b.addEventListener('click', (e) => {
      e.preventDefault();
      sueltos.value = poner() + Number(b.dataset.suma);
      elegirSueltos();
    });
  }
  // Al volver de la página de pago, el navegador puede recordar otra opción
  addEventListener('pageshow', poner);
  poner();
}

// --- La portada se mueve un poco con el ratón ----------------------------------------------------------------
const portada = document.querySelector('.portada');
if (portada && !quieto && matchMedia('(hover: hover)').matches) {
  portada.addEventListener('pointermove', (e) => {
    portada.style.setProperty('--x', (e.clientX / innerWidth - .5).toFixed(3));
    portada.style.setProperty('--y', (e.clientY / innerHeight - .5).toFixed(3));
  });
}

// --- Los aspectos, en 3D -------------------------------------------------------------------------------------
const vitrina = document.querySelector('.vitrina');
if (vitrina) {
  const botones = [...vitrina.querySelectorAll('.todos button')], fijo = vitrina.querySelector('.peana img'), lienzo = vitrina.querySelector('canvas');
  const de = (que) => vitrina.querySelector(`[data-de="${que}"]`);
  let elegido = botones.find((b) => b.getAttribute('aria-pressed') === 'true'), ver = null;
  for (const b of botones) {
    b.addEventListener('click', () => {
      elegido.setAttribute('aria-pressed', 'false');
      b.setAttribute('aria-pressed', 'true');
      elegido = b;
      const { nombre, para, cupones, euros, que } = b.dataset;
      de('nombre').textContent = nombre;
      de('para').textContent = `${/pico/i.test(nombre) ? 'pico' : 'espada'} de ${para}`;
      de('que').textContent = que;
      de('cupones').textContent = cupones;
      de('euros').textContent = euros;
      fijo.src = b.querySelector('img').src;
      ver?.(Number(b.dataset.n));
    });
  }
  // Las formas se piden cuando la vitrina está a punto de verse
  const cerca = new IntersectionObserver(async ([e]) => {
    if (!e.isIntersecting) return;
    cerca.disconnect();
    try {
      const [formas, lamina] = await Promise.all([fetch(vitrina.dataset.formas).then((r) => r.json()), cargar(vitrina.dataset.lamina)]);
      ver = expositor(lienzo, formas.map((f) => f.forma), lamina);
      ver(Number(elegido.dataset.n));
      lienzo.hidden = vitrina.querySelector('.gira').hidden = false;
      fijo.hidden = true;
    } catch (fallo) {
      console.warn('Sin vista en 3D:', fallo.message);
    }
  }, { rootMargin: '600px' });
  cerca.observe(vitrina);
}

function cargar(url) {
  const im = new Image();
  im.src = url;
  return im.decode().then(() => im);
}

/** Dibuja las formas del juego con WebGL. @returns la función que cambia de forma */
function expositor(lienzo, formas, lamina) {
  const g = lienzo.getContext('webgl', { alpha: true, antialias: true, premultipliedAlpha: true });
  if (!g) throw new Error('el navegador no tiene WebGL');
  const programa = g.createProgram();
  const sombreador = (tipo, texto) => {
    const s = g.createShader(tipo);
    g.shaderSource(s, texto);
    g.compileShader(s);
    if (!g.getShaderParameter(s, g.COMPILE_STATUS)) throw new Error(g.getShaderInfoLog(s));
    g.attachShader(programa, s);
  };
  sombreador(g.VERTEX_SHADER, `attribute vec3 sitio, cara; attribute vec2 punto; uniform mat3 giro; uniform vec3 medio; uniform vec2 escala; varying vec3 n; varying vec2 uv;
    void main() { vec3 p = giro * (sitio - medio); n = giro * cara; uv = punto; float lejos = 1. - p.z * .16; gl_Position = vec4(p.xy * escala, -p.z * .2, lejos); }`);
  sombreador(g.FRAGMENT_SHADER, `precision mediump float; varying vec3 n; varying vec2 uv; uniform sampler2D lamina;
    void main() { vec4 c = texture2D(lamina, uv); if (c.a < .5) discard; vec3 k = normalize(n);
      vec3 luz = vec3(.58) + vec3(.72, .69, .64) * max(dot(k, normalize(vec3(.35, .6, .75))), 0.) + vec3(.55, .16, .42) * max(dot(k, normalize(vec3(-.95, .1, -.2))), 0.) + vec3(.16, .24, .6) * max(dot(k, normalize(vec3(.95, -.15, -.25))), 0.);
      gl_FragColor = vec4(min(c.rgb * luz, 1.), 1.); }`);
  g.linkProgram(programa);
  g.useProgram(programa);
  const donde = Object.fromEntries(['giro', 'medio', 'escala'].map((k) => [k, g.getUniformLocation(programa, k)]));

  g.bindTexture(g.TEXTURE_2D, g.createTexture());
  g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, lamina);
  for (const [k, v] of [[g.TEXTURE_MIN_FILTER, g.NEAREST], [g.TEXTURE_MAG_FILTER, g.NEAREST], [g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE]]) g.texParameteri(g.TEXTURE_2D, k, v);
  g.enable(g.DEPTH_TEST);
  g.clearColor(0, 0, 0, 0);

  // Las esquinas de cada cara, en el orden de Minecraft: norte, sur, oeste, este, arriba y abajo. 0 es el lado menor y 1 el mayor.
  const ESQUINAS = [[1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0], [0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1], [0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1], [1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0], [0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0], [0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1]];
  const HACIA = [[0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0], [0, 1, 0], [0, -1, 0]], ORDEN = [0, 1, 2, 0, 2, 3];
  const hechas = formas.map((f) => {
    const datos = [], min = [1e9, 1e9, 1e9], max = [-1e9, -1e9, -1e9];
    for (let i = 0; i < f.length; i += 11) {
      const cara = f[i], uv = f.slice(i + 7, i + 11);
      for (const e of ORDEN) {
        const p = [0, 1, 2].map((eje) => f[i + 1 + eje + 3 * ESQUINAS[cara][e * 3 + eje]] / 256);
        p.forEach((v, eje) => { min[eje] = Math.min(min[eje], v); max[eje] = Math.max(max[eje], v); });
        datos.push(...p, ...HACIA[cara], uv[e < 2 ? 0 : 2] / lamina.width, uv[e === 0 || e === 3 ? 1 : 3] / lamina.height);
      }
    }
    const bufer = g.createBuffer();
    g.bindBuffer(g.ARRAY_BUFFER, bufer);
    g.bufferData(g.ARRAY_BUFFER, new Float32Array(datos), g.STATIC_DRAW);
    const lados = max.map((v, eje) => v - min[eje]);
    return { bufer, vertices: datos.length / 8, medio: max.map((v, eje) => (v + min[eje]) / 2), tam: Math.hypot(lados[1], Math.max(lados[0], lados[2]) * .8) };
  });

  let forma = null, gira = -.6, inclina = .1, impulso = 0, antes = 0, seVe = false, coge = null, entra = 0;
  function pintar(ahora) {
    if (!seVe || !forma) return;
    const paso = Math.min(50, ahora - antes || 0);
    antes = ahora;
    if (!coge) {
      gira += impulso * paso + (quieto ? 0 : paso * .0007);
      impulso *= .94;
      inclina += (.1 - inclina) * .03;
    }
    entra = quieto ? 1 : Math.min(1, entra + paso / 380);
    const w = Math.round(lienzo.clientWidth * Math.min(2, devicePixelRatio)), h = Math.round(lienzo.clientHeight * Math.min(2, devicePixelRatio));
    if (lienzo.width !== w || lienzo.height !== h) {
      lienzo.width = w;
      lienzo.height = h;
    }
    g.viewport(0, 0, w, h);
    g.clear(g.COLOR_BUFFER_BIT | g.DEPTH_BUFFER_BIT);
    // Gira sobre su propio mango, ladeada
    const crece = 1 - (1 - entra) ** 3, y = gira - (1 - crece) * 2.4, [sy, cy, sx, cx, sz, cz] = [Math.sin(y), Math.cos(y), Math.sin(inclina), Math.cos(inclina), Math.sin(-.42), Math.cos(-.42)];
    const m = [[cy, 0, sy], [sx * sy, cx, -sx * cy], [-cx * sy, sx, cx * cy]], z = [m[0].map((v, i) => cz * v - sz * m[1][i]), m[0].map((v, i) => sz * v + cz * m[1][i]), m[2]];
    const e = (1.72 * (.72 + .28 * crece)) / forma.tam;
    g.uniformMatrix3fv(donde.giro, false, [z[0][0], z[1][0], z[2][0], z[0][1], z[1][1], z[2][1], z[0][2], z[1][2], z[2][2]]);
    g.uniform3fv(donde.medio, forma.medio);
    g.uniform2f(donde.escala, e * Math.min(1, h / w), e * Math.min(1, w / h));
    g.drawArrays(g.TRIANGLES, 0, forma.vertices);
    if (!quieto || coge || entra < 1 || Math.abs(impulso) > 1e-5) requestAnimationFrame(pintar);
  }
  const arrancar = () => requestAnimationFrame((t) => { antes = t; pintar(t); });
  new IntersectionObserver(([e]) => {
    if (e.isIntersecting === seVe) return;
    seVe = e.isIntersecting;
    if (seVe) arrancar();
  }).observe(lienzo);
  lienzo.addEventListener('pointerdown', (e) => {
    coge = [e.clientX, e.clientY];
    lienzo.setPointerCapture(e.pointerId);
    if (quieto) arrancar();
  });
  lienzo.addEventListener('pointermove', (e) => {
    if (!coge) return;
    impulso = (e.clientX - coge[0]) * .0009;
    gira += (e.clientX - coge[0]) * .012;
    inclina = Math.max(-.8, Math.min(.9, inclina + (e.clientY - coge[1]) * .008));
    coge = [e.clientX, e.clientY];
  });
  for (const fin of ['pointerup', 'pointercancel']) lienzo.addEventListener(fin, () => { coge = null; });

  return (n) => {
    forma = hechas[n];
    g.bindBuffer(g.ARRAY_BUFFER, forma.bufer);
    [['sitio', 3, 0], ['cara', 3, 12], ['punto', 2, 24]].forEach(([k, cuantos, desde]) => {
      const a = g.getAttribLocation(programa, k);
      g.enableVertexAttribArray(a);
      g.vertexAttribPointer(a, cuantos, g.FLOAT, false, 32, desde);
    });
    entra = 0;
    if (quieto) arrancar();
  };
}
