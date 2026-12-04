/* ============================================================
   Sesión del usuario en la página (solo para MOSTRAR datos)
   - cf_sesion_cliente : { id, nombre, correo, rol }  rol real de la cuenta: ADMIN | CLIENTE
   La seguridad real la aplica el servidor (Spring Security), no este archivo.
   ============================================================ */
function cfGetSesionCliente() {
  return JSON.parse(sessionStorage.getItem('cf_sesion_cliente') || 'null');
}

function cfSetSesionCliente(usuario) {
  sessionStorage.setItem('cf_sesion_cliente', JSON.stringify(usuario));
}

function cfCerrarSesion() {
  sessionStorage.removeItem('cf_sesion_cliente');
}

// "Hola, <primer nombre>" en la portada (index.html). Sin sesión: "Hola, bienvenido".
function cfActualizarSaludo() {
  const el = document.getElementById('heroSaludoNombre');
  if (!el) return;
  const sesion = cfGetSesionCliente();
  const primerNombre = sesion && sesion.nombre ? sesion.nombre.trim().split(/\s+/)[0] : '';
  el.textContent = primerNombre || 'bienvenido';
}

// Sincroniza el navegador con la sesión del servidor:
// el servidor pone data-inicio en <body> solo cuando hay sesión iniciada.
async function cfSincronizarSesion() {
  const haySesionEnServidor = !!document.body.dataset.inicio;
  if (!haySesionEnServidor) {
    cfCerrarSesion();
    return;
  }
  if (cfGetSesionCliente()) return;
  try {
    const me = await cfApi('/api/auth/me');
    cfSetSesionCliente({ id: me.id, nombre: me.nombre, correo: me.correo, rol: me.rol });
  } catch (e) { /* si falla, se muestra sin nombre */ }
}

function cfActualizarSidebarAuth() {
  const sesion = cfGetSesionCliente();
  const loggedOut = document.getElementById('sidebarAuthLoggedOut');
  const loggedIn = document.getElementById('sidebarAuthLoggedIn');
  const nombreEl = document.getElementById('sidebarUserNombre');
  const adminLinks = document.getElementById('sidebarAdminLinks');

  cfActualizarSaludo();
  if (!loggedOut || !loggedIn) return;

  if (sesion) {
    loggedOut.classList.add('d-none');
    loggedIn.classList.remove('d-none');
    if (nombreEl) nombreEl.textContent = sesion.nombre;
    // Solo una cuenta de administrador ve "Cambiar de rol"
    if (adminLinks) adminLinks.classList.toggle('d-none', sesion.rol !== 'ADMIN');
  } else {
    loggedOut.classList.remove('d-none');
    loggedIn.classList.add('d-none');
    if (adminLinks) adminLinks.classList.add('d-none');
  }
}

document.addEventListener('DOMContentLoaded', async function () {
  await cfSincronizarSesion();
  cfActualizarSidebarAuth();
  // Si la página tiene la sección de reservas (index.html), la sincroniza con la sesión
  if (typeof cfActualizarAccesoReservas === 'function') {
    cfActualizarAccesoReservas();
  }

  // Cerrar sesión: el formulario hace POST /logout (con token CSRF); aquí solo se limpia el navegador
  const logoutForm = document.getElementById('logoutClienteForm');
  if (logoutForm) {
    logoutForm.addEventListener('submit', function () {
      cfCerrarSesion();
    });
  }
});
