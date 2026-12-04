function cfRutaVista(ruta) {
  return document.body.dataset.clienteView === 'true' ? `/cliente${ruta}` : ruta;
}

// Lecturas (GET) recientes: evita pedir otra vez lo mismo al cambiar de vista y que la página
// "parpadee" mientras llegan los datos. Se vacía con cualquier cambio (POST, PUT, PATCH, DELETE).
// En el panel admin no se usa, para que siempre vea los datos al día.
const CF_CACHE_GET = new Map();
const CF_CACHE_MS = 15000;

function cfApi(url, opciones = {}) {
  const metodo = (opciones.method || 'GET').toUpperCase();
  if (metodo !== 'GET') CF_CACHE_GET.clear();
  const usaCache = metodo === 'GET' && opciones.body === undefined && !window.location.pathname.startsWith('/admin');
  if (!usaCache) return cfApiDirecto(url, opciones);

  const guardado = CF_CACHE_GET.get(url);
  if (guardado && Date.now() - guardado.hora < CF_CACHE_MS) return guardado.promesa;
  const promesa = cfApiDirecto(url, opciones);
  CF_CACHE_GET.set(url, { hora: Date.now(), promesa: promesa });
  promesa.catch(function () { CF_CACHE_GET.delete(url); });
  return promesa;
}

async function cfApiDirecto(url, opciones = {}) {
  const metodo = (opciones.method || 'GET').toUpperCase();
  const config = {
    method: metodo,
    headers: { 'Content-Type': 'application/json' }
  };
  const csrfToken = document.querySelector('meta[name="_csrf"]');
  const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(metodo) && csrfToken && csrfHeader) {
    config.headers[csrfHeader.content] = csrfToken.content;
  }
  if (opciones.body !== undefined) {
    config.body = JSON.stringify(opciones.body);
  }

  let resp;
  try {
    resp = await fetch(url, config);
  } catch (err) {
    throw { status: 0, errores: [], mensaje: 'No se pudo conectar con el servidor.' };
  }

  const datos = resp.status === 204 ? null : await resp.json().catch(() => null);

  if (!resp.ok) {
    throw {
      status: resp.status,
      errores: (datos && datos.errors) || [],      // 400 de validación: [{field, defaultMessage}]
      mensaje: (datos && datos.message) || 'Error inesperado'
    };
  }
  return datos;
}

// Convierte el error de cfApi en un texto legible para el usuario
function cfTextoError(e) {
  if (e.status === 400 && e.errores && e.errores.length) {
    return e.errores.map(x => x.defaultMessage).join('\n');
  }
  return e.mensaje || '¿Estas seguro de realizar esta acción?.';
}

/* ============================================================
   Navegación sin recargar (zona de cliente y zona pública)
   - Cliente (<body data-cliente-view="true">): /cliente/index <-> /cliente/categoria
   - Público (sin sesión): /, /index <-> /categoria
   - Pide la página al servidor con fetch (Spring Security sigue decidiendo el acceso),
     cambia solo el contenido y actualiza la URL.
   - Si algo falla (sesión vencida, redirección, error), se navega de la forma normal.
   - Cliente: replaceState, para que historial.js siga controlando la flecha "atrás".
     Público: pushState + popstate, para que las flechas del navegador funcionen normal.
   - Login, /rol, /admin y cerrar sesión no se tocan: son páginas distintas y recargan.
   ============================================================ */
(function () {
  const RUTAS = {
    cliente: ['/cliente/index', '/cliente/categoria'],
    publica: ['/', '/index', '/categoria']
  };
  let navegacion = 0;
  let scriptsCargados = null;
  let rutaMostrada = window.location.pathname + window.location.search;

  // Zona de una página: 'cliente', 'publica' (sin sesión) u otra cosa (null = no se toca)
  function zonaDe(body) {
    if (!body) return null;
    if (body.dataset.clienteView === 'true') return 'cliente';
    if (!body.dataset.inicio) return 'publica';
    return null;
  }

  function zonaActual() {
    const zona = zonaDe(document.body);
    return zona && RUTAS[zona].includes(window.location.pathname) ? zona : null;
  }

  document.addEventListener('click', function (e) {
    if (e.defaultPrevented || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    const zona = zonaActual();
    if (!zona) return;

    const enlace = e.target.closest && e.target.closest('a[href]');
    if (!enlace || (enlace.target && enlace.target !== '_self') || enlace.hasAttribute('download')) return;

    const destino = new URL(enlace.href, window.location.href);
    if (destino.origin !== window.location.origin || !RUTAS[zona].includes(destino.pathname)) return;

    const mismaPagina = destino.pathname === window.location.pathname && destino.search === window.location.search;
    if (mismaPagina && destino.hash) return;   // ancla en la misma página: la maneja el navegador
    e.preventDefault();
    if (mismaPagina) {                          // mismo lugar sin ancla: solo subir
      window.scrollTo(0, 0);
      return;
    }
    cfIrA(destino, true);
  });

  // Flechas del navegador en la zona pública: se carga la página de esa entrada del historial
  window.addEventListener('popstate', function () {
    if (zonaActual() !== 'publica') return;    // en la zona de cliente lo controla historial.js
    const ruta = window.location.pathname + window.location.search;
    if (ruta === rutaMostrada) return;          // solo cambió el #ancla
    if (!RUTAS.publica.includes(window.location.pathname)) {
      window.location.reload();                 // la entrada es de otra página (login, etc.)
      return;
    }
    cfIrA(new URL(window.location.href), false);
  });

  function cargarScript(src) {
    return new Promise(function (resolver, rechazar) {
      const s = document.createElement('script');
      s.src = src;
      s.onload = resolver;
      s.onerror = rechazar;
      document.body.appendChild(s);
    });
  }

  async function asegurarScripts(doc) {
    if (!scriptsCargados) {
      scriptsCargados = new Set(Array.from(document.querySelectorAll('script[src]')).map(s => s.src));
    }
    const pendientes = Array.from(doc.querySelectorAll('script[src]'))
      .map(s => new URL(s.getAttribute('src'), window.location.href).href)
      .filter(src => !scriptsCargados.has(src));
    for (const src of pendientes) {
      await cargarScript(src);
      scriptsCargados.add(src);
    }
  }

  async function cfIrA(destino, guardarHistorial) {
    const turno = ++navegacion;
    const zona = zonaActual();
    try {
      // Mientras llega la página, se piden (y quedan en caché) los datos que va a necesitar
      const datos = [cfApi('/api/categorias')];
      const cat = destino.pathname.endsWith('/categoria') ? destino.searchParams.get('cat') : null;
      if (cat) datos.push(cfApi('/api/productos?categoria=' + encodeURIComponent(cat)));
      // Se espera a los datos (máx. 1,5 s) antes de cambiar la página: así aparece ya completa
      const datosListos = Promise.race([
        Promise.allSettled(datos),
        new Promise(function (r) { setTimeout(r, 1500); })
      ]);

      const resp = await fetch(destino.pathname + destino.search, {
        credentials: 'same-origin',
        headers: { 'X-Requested-With': 'cf-spa' }
      });
      const tipo = resp.headers.get('content-type') || '';
      if (!resp.ok || resp.redirected || new URL(resp.url).pathname !== destino.pathname || !tipo.includes('text/html')) {
        throw new Error('respuesta no válida');
      }
      const doc = new DOMParser().parseFromString(await resp.text(), 'text/html');
      if (zonaDe(doc.body) !== zona) throw new Error('la página es de otra zona');
      if (turno !== navegacion) return;

      await asegurarScripts(doc);
      await datosListos;
      if (turno !== navegacion) return;

      // Título (categoria.js lo cambia por su id) y hojas de estilo nuevas
      const tituloActual = document.querySelector('title');
      const tituloNuevo = doc.querySelector('title');
      if (tituloActual && tituloNuevo) {
        tituloActual.id = tituloNuevo.id;
        tituloActual.textContent = tituloNuevo.textContent;
      }
      doc.querySelectorAll('link[rel="stylesheet"]').forEach(function (l) {
        const href = new URL(l.getAttribute('href'), window.location.href).href;
        const existe = Array.from(document.querySelectorAll('link[rel="stylesheet"]')).some(x => x.href === href);
        if (!existe) document.head.appendChild(document.importNode(l, true));
      });

      // Contenido: se reemplaza el <body> (sin sus <script>, que ya están cargados)
      Array.from(document.body.attributes).forEach(function (a) {
        if (a.name.startsWith('data-')) document.body.removeAttribute(a.name);
      });
      Object.keys(doc.body.dataset).forEach(k => { document.body.dataset[k] = doc.body.dataset[k]; });
      document.body.removeAttribute('style');
      document.body.className = doc.body.className;
      doc.body.querySelectorAll('script').forEach(s => s.remove());
      // Lo fijo (navbar, pie, barra lateral, WhatsApp) no se toca: solo se cambia lo demás
      const FIJOS = ['#mainNav', '#carritoComponents', 'footer.footer', '#sidebarLocal', 'a.whatsapp-float'];
      const fijosActuales = new Set();
      const nuevos = Array.from(doc.body.childNodes).map(function (n) {
        const fijo = n.nodeType === 1 && FIJOS.find(sel => n.matches(sel));
        const actual = fijo && Array.from(document.body.children).find(el => el.matches(fijo));
        if (actual) fijosActuales.add(actual);
        return actual || document.adoptNode(n);
      });
      Array.from(document.body.childNodes).forEach(function (n) {
        if (!fijosActuales.has(n)) n.remove();
      });
      let siguiente = null;                       // se inserta de atrás hacia adelante
      for (let i = nuevos.length - 1; i >= 0; i--) {
        if (!fijosActuales.has(nuevos[i])) document.body.insertBefore(nuevos[i], siguiente);
        siguiente = nuevos[i];
      }
      const menuMovil = document.getElementById('navbarSupportedContent');
      if (menuMovil) menuMovil.classList.remove('show');

      // URL nueva (solo si se llegó por un clic) y arranque de los scripts de la página
      const url = destino.pathname + destino.search + destino.hash;
      if (guardarHistorial) {
        if (zona === 'publica') window.history.pushState(null, '', url);
        else window.history.replaceState(window.history.state, '', url);
      }
      rutaMostrada = destino.pathname + destino.search;
      document.dispatchEvent(new Event('DOMContentLoaded'));

      const ancla = destino.hash ? document.getElementById(decodeURIComponent(destino.hash.slice(1))) : null;
      if (ancla) ancla.scrollIntoView(); else window.scrollTo(0, 0);
    } catch (err) {
      if (guardarHistorial) window.location.href = destino.href;   // respaldo: navegación normal
      else window.location.reload();
    }
  }
})();
