'use strict';

// Copiar direcciones
async function copiar(texto) {
  try {
    await navigator.clipboard.writeText(texto);
    return true;
  } catch {
    // Navegadores sin permiso de portapapeles
    const t = document.createElement('textarea');
    t.value = texto;
    document.body.append(t);
    t.select();
    const bien = document.execCommand('copy');
    t.remove();
    return bien;
  }
}
for (const b of document.querySelectorAll('[data-copiar]')) {
  const antes = b.textContent;
  let reloj;
  b.setAttribute('aria-live', 'polite');
  b.addEventListener('click', async () => {
    b.textContent = (await copiar(b.dataset.copiar)) ? 'Copiado' : b.dataset.copiar;
    clearTimeout(reloj);
    reloj = setTimeout(() => { b.textContent = antes; }, 2000);
  });
}

// Estado del servidor
const estado = document.getElementById('estado');
const texto = estado.querySelector('.texto');
async function mirar() {
  if (document.hidden) return;
  let e;
  try {
    e = await (await fetch('/api/estado')).json();
  } catch {
    return;
  }
  // Si no se sabe (null), no se dice nada.
  estado.classList.toggle('si', e.enLinea === true);
  estado.classList.toggle('no', e.enLinea === false);
  const nuevo = e.enLinea ? `${e.jugadores}/${e.maximo} jugando` : e.enLinea === false ? 'Apagado ahora' : '';
  if (texto.textContent !== nuevo) texto.textContent = nuevo;
}
mirar();
setInterval(mirar, 30_000);
document.addEventListener('visibilitychange', mirar);

// Fotos en grande
const visor = document.getElementById('visor');
if (visor) {
  document.querySelector('.galeria').addEventListener('click', (ev) => {
    const foto = ev.target.closest('.foto');
    if (!foto || ev.ctrlKey || ev.metaKey) return;
    ev.preventDefault();
    const img = foto.querySelector('img');
    visor.querySelector('img').src = foto.href;
    visor.querySelector('img').alt = img.alt;
    visor.querySelector('p').textContent = foto.querySelector('span')?.textContent || '\u00a0';
    visor.showModal();
  });
  visor.addEventListener('click', (ev) => {
    if (ev.target === visor || ev.target.closest('button')) visor.close();
  });
}
