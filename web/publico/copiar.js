'use strict';
// Botones que copian un texto: los usan la portada y la guía.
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
    b.textContent = (await copiar(b.dataset.copiar)) ? '¡Copiado!' : b.dataset.copiar;
    clearTimeout(reloj);
    reloj = setTimeout(() => { b.textContent = antes; }, 2000);
  });
}
