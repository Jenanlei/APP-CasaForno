/* Paso 2 (solo ADMIN): elegir con qué rol se ingresa.
   El rol se guarda en la sesión del SERVIDOR (POST /api/auth/rol); si la cuenta
   no es de administrador, el servidor rechaza la petición. */
document.addEventListener('DOMContentLoaded', async function () {
  // Nombre para el saludo (la página ya fue autorizada por el servidor)
  let sesion = cfGetSesionCliente();
  if (!sesion) {
    try {
      const me = await cfApi('/api/auth/me');
      sesion = { id: me.id, nombre: me.nombre, correo: me.correo, rol: me.rol };
      cfSetSesionCliente(sesion);
    } catch (e) {
      sesion = { nombre: 'Administrador' };
    }
  }
  document.getElementById('rolNombre').textContent = sesion.nombre;

  const opciones = document.querySelectorAll('.rol-opcion');
  const btnContinuar = document.getElementById('btnContinuarRol');
  let elegido = null;

  opciones.forEach(function (op) {
    op.addEventListener('click', function () {
      elegido = op.dataset.rol;
      opciones.forEach(function (o) {
        const activo = o === op;
        o.classList.toggle('activo', activo);
        o.setAttribute('aria-checked', activo);
      });
      btnContinuar.disabled = false;
    });
  });

  btnContinuar.addEventListener('click', async function () {
    if (!elegido) return;
    btnContinuar.disabled = true;
    try {
      await cfApi('/api/auth/rol', { method: 'POST', body: { rol: elegido } });
      window.location.href = elegido === 'ADMIN' ? '/admin' : '/cliente/index';
    } catch (err) {
      btnContinuar.disabled = false;
      alert(cfTextoError(err));
    }
  });

  // Cerrar sesión: el formulario hace POST /logout; aquí solo se limpia el navegador
  document.getElementById('formSalirRol').addEventListener('submit', function () {
    cfCerrarSesion();
  });
});
