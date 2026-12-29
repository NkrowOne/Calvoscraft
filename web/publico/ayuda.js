'use strict';
// La guía enseña un capítulo cada vez. Sin este guion, salen todos seguidos.
(() => {
  const $ = (s) => document.querySelector(s);
  const capitulos = [...document.querySelectorAll('.capitulo')];
  const titulo = (c) => c.querySelector('h2').textContent;

  const guardado = {
    leer(clave) { try { return localStorage.getItem(clave); } catch { return null; } },
    poner(clave, valor) { try { localStorage.setItem(clave, valor); } catch { /* navegación privada */ } },
  };

  // Índice, por grupos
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

  const abrir = $('.indice-abrir');
  const desplegar = (si) => {
    lista.classList.toggle('abierto', si);
    abrir.setAttribute('aria-expanded', si);
  };
  abrir.addEventListener('click', () => desplegar(!lista.classList.contains('abierto')));

  function pasar(boton, c) {
    boton.hidden = !c;
    if (!c) return;
    boton.href = '#' + c.id;
    boton.textContent = titulo(c);
  }

  function ensenar(mover) {
    const elegido = capitulos.find((c) => '#' + c.id === location.hash);
    // Un enlace a otra parte de la página, como «Ir a la guía», no cambia de capítulo.
    if (!elegido && mover) return;
    const c = elegido || capitulos[0], i = capitulos.indexOf(c);
    for (const otro of capitulos) otro.hidden = otro !== c;
    for (const [id, a] of enlaces) {
      if (id === c.id) a.setAttribute('aria-current', 'true');
      else a.removeAttribute('aria-current');
    }
    abrir.firstElementChild.textContent = `${i + 1} de ${capitulos.length} · ${titulo(c)}`;
    pasar($('#anterior'), capitulos[i - 1]);
    pasar($('#siguiente'), capitulos[i + 1]);
    desplegar(false);
    if (elegido) {
      const arriba = $('.guia-cuerpo').getBoundingClientRect().top + scrollY - $('.menu').offsetHeight;
      if (!mover || scrollY > arriba) scrollTo({ top: mover ? arriba : 0, behavior: 'instant' });
    }
    if (mover) {
      const h = c.querySelector('h2');
      h.tabIndex = -1;
      h.focus({ preventScroll: true });
    }
  }

  // Java o Bedrock
  const edicion = $('.edicion');
  if (edicion) {
    const elegir = (cual) => {
      document.body.classList.toggle('java', cual === 'java');
      document.body.classList.toggle('bedrock', cual === 'bedrock');
      for (const b of edicion.children) b.setAttribute('aria-pressed', b.dataset.edicion === cual);
    };
    for (const b of edicion.children) {
      b.addEventListener('click', () => { elegir(b.dataset.edicion); guardado.poner('edicion', b.dataset.edicion); });
    }
    const movil = /Android|iPhone|iPad/.test(navigator.userAgent) || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);
    elegir(guardado.leer('edicion') || (movil ? 'bedrock' : 'java'));
    edicion.hidden = false;
  }

  document.body.classList.add('guiada');
  $('.indice').hidden = false;
  $('.pasar').hidden = false;
  history.scrollRestoration = 'manual';
  ensenar(false);
  addEventListener('hashchange', () => ensenar(true));
})();
