'use strict';
// La guía enseña un capítulo cada vez, con índice y buscador. Sin este guion, salen todos seguidos.
(() => {
  const $ = (s, en = document) => en.querySelector(s);
  const todos = (s, en = document) => [...en.querySelectorAll(s)];
  const capitulos = todos('.capitulo');
  const titulo = (c) => $('h2', c).textContent;

  const guardado = {
    leer(clave) { try { return localStorage.getItem(clave); } catch { return null; } },
    poner(clave, valor) { try { localStorage.setItem(clave, valor); } catch { /* navegación privada */ } },
  };

  // --- Índice, por grupos ---
  const lista = $('#indice');
  const enlaces = new Map();
  let grupo, ul;
  for (const c of capitulos) {
    if (c.dataset.grupo !== grupo) {
      grupo = c.dataset.grupo;
      const t = document.createElement('p');
      t.textContent = grupo;
      ul = document.createElement('ul');
      lista.append(t, ul);
    }
    const li = document.createElement('li'), a = document.createElement('a');
    a.href = '#' + c.id;
    a.textContent = titulo(c);
    li.append(a);
    ul.append(li);
    enlaces.set(c.id, a);
  }

  capitulos.forEach((c, i) => { $('h2', c).dataset.numero = `${c.dataset.grupo}, ${i + 1} de ${capitulos.length}`; });

  const abrir = $('.indice-abrir'), panel = $('#panel');
  const desplegar = (si) => {
    panel.classList.toggle('abierto', si);
    abrir.setAttribute('aria-expanded', si);
  };
  abrir.addEventListener('click', () => desplegar(!panel.classList.contains('abierto')));
  $('.indice-buscar').addEventListener('click', () => { desplegar(true); buscar.focus(); });
  // En pantallas estrechas, el panel se cierra al tocar fuera de él
  addEventListener('click', (ev) => { if (!ev.target.closest('.indice')) desplegar(false); });

  // --- Capítulos ---
  function pasar(boton, c) {
    boton.hidden = !c;
    if (!c) return;
    boton.href = '#' + c.id;
    boton.textContent = titulo(c);
  }

  /** Lo que señala la dirección, si está en la guía: un capítulo o algo de dentro. */
  function senalado() {
    const e = location.hash.length > 1 && document.getElementById(location.hash.slice(1));
    return e && e.closest('.capitulo') ? e : null;
  }

  function ensenar(destino, mover) {
    const c = destino ? destino.closest('.capitulo') : capitulos[0], i = capitulos.indexOf(c);
    for (const otro of capitulos) otro.hidden = otro !== c;
    for (const [id, a] of enlaces) {
      if (id === c.id) a.setAttribute('aria-current', 'true');
      else a.removeAttribute('aria-current');
    }
    abrir.firstElementChild.textContent = `${i + 1} de ${capitulos.length} · ${titulo(c)}`;
    pasar($('#anterior'), capitulos[i - 1]);
    pasar($('#siguiente'), capitulos[i + 1]);
    desplegar(false);
    if (!destino) return;
    if (destino !== c) {
      for (let d = destino.closest('details'); d; d = d.parentElement.closest('details')) d.open = true;
      destino.scrollIntoView({ block: destino.matches('details') ? 'start' : 'center', behavior: 'instant' });
      const foco = $('summary, button', destino) || destino;
      if (foco === destino) foco.tabIndex = -1;
      foco.focus({ preventScroll: true });
      destino.classList.remove('hallado');
      void destino.offsetWidth; // para que el aviso se vea también al repetir
      destino.classList.add('hallado');
      return;
    }
    const arriba = $('.guia-cuerpo').getBoundingClientRect().top + scrollY - $('.menu').offsetHeight;
    if (!mover || scrollY > arriba) scrollTo({ top: mover ? arriba : 0, behavior: 'instant' });
    if (mover) {
      const h = $('h2', c);
      h.tabIndex = -1;
      h.focus({ preventScroll: true });
    }
  }

  // --- Java o Bedrock ---
  const edicion = $('.edicion');
  let fichas = null; // lo que encuentra el buscador, que cambia con la edición
  if (edicion) {
    const elegir = (cual) => {
      document.body.classList.toggle('java', cual === 'java');
      document.body.classList.toggle('bedrock', cual === 'bedrock');
      for (const b of edicion.children) b.setAttribute('aria-pressed', b.dataset.edicion === cual);
      fichas = null;
    };
    for (const b of edicion.children) {
      b.addEventListener('click', () => { elegir(b.dataset.edicion); guardado.poner('edicion', b.dataset.edicion); if (buscar.value) mostrar(); });
    }
    const movil = /Android|iPhone|iPad/.test(navigator.userAgent) || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);
    elegir(guardado.leer('edicion') || (movil ? 'bedrock' : 'java'));
    edicion.hidden = false;
  }
  const laOtra = () => (document.body.classList.contains('java') ? '.solo-bedrock' : '.solo-java');
  const deEstaEdicion = (e) => !e.closest(laOtra());
  function texto(e) {
    if (!$(laOtra(), e)) return e.textContent;
    const copia = e.cloneNode(true);
    for (const x of todos(laOtra(), copia)) x.remove();
    return copia.textContent;
  }

  // --- Buscador: sin tildes ni mayúsculas, y tienen que estar todas las palabras ---
  const llano = (t) => t.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/\s+/g, ' ').trim();
  const VACIAS = new Set('a al como con cual cuando de del donde el en es esta hago hay la las lo los me mi mis para por puedo que quiero se si son su sus un una y'.split(' '));
  function palabras(texto) {
    const p = llano(texto).split(/[^a-z0-9ñ/.]+/).filter(Boolean);
    const utiles = p.filter((x) => !VACIAS.has(x));
    // «Cofres» también encuentra «cofre», y «misiones», «misión»
    return (utiles.length ? utiles : p).map((x) => (x.length > 5 && x.endsWith('es') ? x.slice(0, -2) : x.length > 3 && x.endsWith('s') ? x.slice(0, -1) : x));
  }

  function reunir() {
    fichas = [];
    const poner = (donde, nombre, todo, peso, de) => {
      nombre = nombre.trim().replace(/[.,:]$/, '');
      fichas.push({ donde, nombre, de, titulo: llano(nombre), texto: llano(todo), peso });
    };
    for (const c of capitulos) {
      const de = titulo(c);
      poner(c, de, todos('.entradilla', c).map(texto).join(' ') + ' ' + (c.dataset.busca || ''), 7, '');
      for (const d of todos('.mas', c)) poner(d, texto($('summary b', d)), texto(d) + ' ' + (d.dataset.busca || ''), 5, de);
      for (const d of todos('.preguntas details', c)) poner(d, texto($('summary', d)), texto(d), 3, de);
      for (const li of todos('.copiables li', c)) poner(li, texto($('button', li)), texto(li), 4, de);
      for (const li of todos('.lista-pasos li, .ordenes:not(.copiables) li, .fichas li, .teclas div, .aviso', c)) {
        if (!li.closest('.mas')) poner(li, texto($('b, code', li) || li), texto(li), 0, de);
      }
    }
  }

  function puntos(f, buscadas) {
    let total = f.peso;
    for (const p of buscadas) {
      const enTitulo = (' ' + f.titulo).indexOf(p), enTexto = (' ' + f.texto).indexOf(p);
      if (enTitulo < 0 && enTexto < 0) return 0;
      const empieza = (t, n) => /[^a-z0-9ñ]/.test((' ' + t)[n - 1]);
      total += enTitulo >= 0 ? (empieza(f.titulo, enTitulo) ? 10 : 4) : 0;
      total += enTexto >= 0 ? (empieza(f.texto, enTexto) ? 2 : 1) : 0;
    }
    return total;
  }

  const buscar = $('#buscar'), resultados = $('.resultados'), nada = $('#panel .nada');
  function mostrar() {
    const buscadas = palabras(buscar.value), hay = buscadas.length > 0;
    lista.hidden = hay;
    resultados.hidden = !hay;
    nada.hidden = true;
    if (!hay) return;
    if (!fichas) reunir();
    const mejores = fichas.filter((f) => deEstaEdicion(f.donde)).map((f) => [puntos(f, buscadas), f]).filter(([n]) => n > 0).sort((a, b) => b[0] - a[0]).slice(0, 10);
    resultados.replaceChildren(...mejores.map(([, f]) => {
      const li = document.createElement('li'), a = document.createElement('a'), b = document.createElement('b');
      a.href = '#' + (f.donde.id || f.donde.closest('[id]').id);
      b.textContent = f.nombre;
      a.append(b);
      if (f.de) {
        const s = document.createElement('small');
        s.textContent = f.de;
        a.append(s);
      }
      a.addEventListener('click', (ev) => {
        if (ev.ctrlKey || ev.metaKey || ev.shiftKey) return;
        ev.preventDefault();
        if (location.hash !== a.hash) history.pushState(null, '', a.hash);
        ensenar(f.donde, true);
      });
      li.append(a);
      return li;
    }));
    nada.hidden = mejores.length > 0;
  }
  buscar.addEventListener('input', mostrar);
  buscar.addEventListener('keydown', (ev) => {
    if (ev.key === 'Escape') { buscar.value = ''; mostrar(); }
    if (ev.key === 'Enter') $('a', resultados)?.click();
    if (ev.key === 'ArrowDown') { ev.preventDefault(); $('a', resultados)?.focus(); }
  });
  resultados.addEventListener('keydown', (ev) => {
    const otro = { ArrowDown: 'nextElementSibling', ArrowUp: 'previousElementSibling' }[ev.key];
    if (!otro) return;
    ev.preventDefault();
    const li = document.activeElement.parentElement[otro];
    (li ? li.firstElementChild : buscar).focus();
  });
  if (edicion) edicion.addEventListener('click', mostrar);

  // --- Filtro de la lista de comandos ---
  const filtro = $('#filtro'), ninguno = $('#comandos .nada');
  filtro.hidden = false;
  filtro.addEventListener('input', () => {
    const buscadas = palabras(filtro.value);
    let hay = false;
    for (const tema of todos('.tema')) {
      const nombre = llano($('h3', tema).textContent);
      let alguno = false;
      for (const li of todos('li', tema)) {
        const texto = nombre + ' ' + llano(li.textContent);
        li.hidden = !buscadas.every((p) => texto.includes(p));
        if (!li.hidden && deEstaEdicion(li)) alguno = true;
      }
      tema.hidden = !alguno;
      if (alguno) hay = true;
    }
    ninguno.hidden = hay;
  });

  // --- Comparar dos fotos ---
  for (const mando of todos('.cotejo input')) {
    mando.hidden = false;
    mando.addEventListener('input', () => mando.parentElement.style.setProperty('--corte', mando.value + '%'));
  }

  document.body.classList.add('guiada');
  $('.indice').hidden = false;
  $('.pasar').hidden = false;
  history.scrollRestoration = 'manual';
  ensenar(senalado(), false);
  // Al terminar de cargar, el navegador salta por su cuenta al ancla: se corrige, salvo que ya se esté usando la página.
  let tocado = false;
  for (const que of ['wheel', 'touchstart', 'pointerdown', 'keydown']) addEventListener(que, () => { tocado = true; }, { once: true, passive: true });
  addEventListener('load', () => requestAnimationFrame(() => { if (!tocado) ensenar(senalado(), false); }));
  // Un enlace a otra parte de la página, como «Ir a la guía», no cambia de capítulo.
  addEventListener('hashchange', () => { const e = senalado(); if (e) ensenar(e, true); });
})();
