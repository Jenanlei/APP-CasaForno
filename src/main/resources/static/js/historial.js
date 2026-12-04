/* ============================================================
   Botón "atrás" con sesión iniciada
   El servidor pone data-inicio="/ruta" en <body> solo cuando hay sesión.
   Al retroceder, el usuario se queda en su página principal (no sale del sistema
   ni vuelve al login). Sin sesión, no se hace nada.
   Los enlaces internos (#nosotros, #reservas...) NO se tocan: funcionan normal.
   Nota: esto no puede impedir que el usuario escriba otra dirección en el navegador;
   eso lo bloquea el servidor con Spring Security (SecurityConfig).
   ============================================================ */
(function () {
  const inicio = document.body && document.body.dataset.inicio;
  if (!inicio) return;

  // Marca la entrada actual y deja una entrada extra encima para detectar el botón "atrás"
  history.replaceState({ cf: 'base' }, '', window.location.href);
  history.pushState({ cf: 'actual' }, '', window.location.href);

  window.addEventListener('popstate', function (e) {
    // Un clic en un enlace #ancla crea una entrada SIN marca (state null): se ignora.
    // Solo las entradas marcadas por este script vienen de las flechas del navegador.
    if (e.state && e.state.cf) {
      window.location.replace(inicio);
    }
  });

  // Si el navegador restaura la página desde su caché, se vuelve a pedir al servidor
  window.addEventListener('pageshow', function (e) {
    if (e.persisted) window.location.reload();
  });
})();
