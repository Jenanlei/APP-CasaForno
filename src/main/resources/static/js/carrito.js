const CF_CARRITO_KEY = 'cf_carrito';
const CF_WHATSAPP_PEDIDOS = '51949224300';
const CF_TARIFA_DELIVERY = 2;
let cfCatalogoCarrito = new Map();
let cfCarritoPreparado = false;

function cfLeerCarrito() {
  try {
    const guardado = JSON.parse(localStorage.getItem(CF_CARRITO_KEY) || '[]');
    if (!Array.isArray(guardado)) return [];
    return guardado
      .filter(item => Number.isInteger(Number(item.id)) && Number(item.id) > 0
        && Number.isInteger(Number(item.cantidad)) && Number(item.cantidad) > 0)
      .map(item => ({ id: Number(item.id), cantidad: Math.min(Number(item.cantidad), 20) }));
  } catch (error) {
    return [];
  }
}

function cfGuardarCarrito(items) {
  localStorage.setItem(CF_CARRITO_KEY, JSON.stringify(items.map(item => ({
    id: item.id,
    cantidad: item.cantidad
  }))));
}

function cfEscaparCarrito(texto) {
  const reemplazos = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  return String(texto == null ? '' : texto).replace(/[&<>"']/g, caracter => reemplazos[caracter]);
}

function cfDineroCarrito(monto) {
  return `S/ ${Number(monto || 0).toFixed(2)}`;
}

async function cfCargarCatalogoCarrito() {
  const productos = await cfApi('/api/productos');
  cfCatalogoCarrito = new Map(productos.map(producto => [Number(producto.id), producto]));
}

async function cfRenderizarCarrito() {
  const lista = cfLeerCarrito();
  const insignia = document.getElementById('carritoInsignia');
  const lineas = document.getElementById('carritoLineas');
  const subtotalEl = document.getElementById('carritoSubtotal');
  const continuar = document.getElementById('btnContinuarCompra');
  if (!insignia || !lineas || !subtotalEl || !continuar) return;

  insignia.textContent = lista.reduce((total, item) => total + item.cantidad, 0);
  continuar.disabled = lista.length === 0;
  if (!lista.length) {
    lineas.innerHTML = '<p class="text-muted text-center py-4">Tu carrito está vacío.</p>';
    subtotalEl.textContent = cfDineroCarrito(0);
    return;
  }

  try {
    await cfCargarCatalogoCarrito();
  } catch (error) {
    lineas.innerHTML = '<p class="text-danger">No se pudo cargar la carta. Inténtalo nuevamente.</p>';
    continuar.disabled = true;
    return;
  }

  let subtotal = 0;
  lineas.innerHTML = lista.map(item => {
    const producto = cfCatalogoCarrito.get(item.id);
    if (!producto || producto.visible === false) {
      return `<div class="border-bottom py-3 d-flex justify-content-between align-items-center">
        <span class="text-muted">Producto no disponible</span>
        <button type="button" class="btn btn-sm btn-outline-danger" data-carrito-accion="quitar" data-producto-id="${item.id}" aria-label="Quitar producto">
          <i class="bi bi-trash"></i>
        </button>
      </div>`;
    }
    const precio = Number(producto.precio);
    subtotal += precio * item.cantidad;
    return `<div class="border-bottom py-3 d-flex justify-content-between gap-3">
      <div class="flex-grow-1">
        <h3 class="h6 mb-1">${cfEscaparCarrito(producto.nombre)}</h3>
        <p class="small text-muted mb-2">${cfDineroCarrito(precio)} c/u</p>
        <div class="btn-group btn-group-sm" role="group" aria-label="Cantidad">
          <button type="button" class="btn btn-outline-secondary" data-carrito-accion="menos" data-producto-id="${item.id}" aria-label="Reducir cantidad">−</button>
          <span class="btn btn-outline-secondary disabled">${item.cantidad}</span>
          <button type="button" class="btn btn-outline-secondary" data-carrito-accion="mas" data-producto-id="${item.id}" aria-label="Aumentar cantidad" ${item.cantidad >= 20 ? 'disabled' : ''}>+</button>
        </div>
      </div>
      <div class="text-end">
        <strong>${cfDineroCarrito(precio * item.cantidad)}</strong>
        <button type="button" class="btn btn-link btn-sm text-danger d-block ms-auto" data-carrito-accion="quitar" data-producto-id="${item.id}">Quitar</button>
      </div>
    </div>`;
  }).join('');

  subtotalEl.textContent = cfDineroCarrito(subtotal);
  continuar.disabled = !lista.some(item => {
    const producto = cfCatalogoCarrito.get(item.id);
    return producto && producto.visible !== false;
  });
  cfActualizarTotalCheckout();
}

function cfActualizarTotalCheckout() {
  const totalEl = document.getElementById('checkoutTotal');
  if (!totalEl) return;
  const subtotal = cfLeerCarrito().reduce((suma, item) => {
    const producto = cfCatalogoCarrito.get(item.id);
    return producto && producto.visible !== false ? suma + Number(producto.precio) * item.cantidad : suma;
  }, 0);
  const delivery = document.getElementById('checkoutEntrega')?.value === 'DELIVERY' ? CF_TARIFA_DELIVERY : 0;
  totalEl.textContent = cfDineroCarrito(subtotal + delivery);
}

function cfAgregarAlCarrito(productoId) {
  const id = Number(productoId);
  if (!Number.isInteger(id) || id < 1) return;
  const items = cfLeerCarrito();
  const actual = items.find(item => item.id === id);
  if (actual) {
    if (actual.cantidad >= 20) {
      alert('La cantidad máxima por producto es 20.');
      return;
    }
    actual.cantidad += 1;
  } else {
    items.push({ id, cantidad: 1 });
  }
  cfGuardarCarrito(items);
  cfRenderizarCarrito();
}

function cfCambiarCantidadCarrito(id, accion) {
  const items = cfLeerCarrito();
  const actual = items.find(item => item.id === id);
  if (!actual) return;
  if (accion === 'quitar' || (accion === 'menos' && actual.cantidad === 1)) {
    cfGuardarCarrito(items.filter(item => item.id !== id));
  } else if (accion === 'menos') {
    actual.cantidad -= 1;
    cfGuardarCarrito(items);
  } else if (accion === 'mas' && actual.cantidad < 20) {
    actual.cantidad += 1;
    cfGuardarCarrito(items);
  }
  cfRenderizarCarrito();
}

function cfPrepararCheckout() {
  const form = document.getElementById('checkoutForm');
  const offcanvas = document.getElementById('carritoOffcanvas');
  if (!form || !offcanvas) return;

  const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('checkoutModal'));
  const entrega = document.getElementById('checkoutEntrega');
  const direccionWrap = document.getElementById('checkoutDireccionWrap');
  const direccion = document.getElementById('checkoutDireccion');
  const pago = document.getElementById('checkoutPago');
  const codigoWrap = document.getElementById('checkoutCodigoWrap');
  const codigo = document.getElementById('checkoutCodigo');
  const telefono = document.getElementById('checkoutTelefono');
  const errorEl = document.getElementById('checkoutError');

  const actualizarEntrega = () => {
    const esDelivery = entrega.value === 'DELIVERY';
    direccionWrap.classList.toggle('d-none', !esDelivery);
    direccion.required = esDelivery;
    cfActualizarTotalCheckout();
  };
  const actualizarPago = () => {
    const transferencia = pago.value === 'YAPE_PLIN';
    codigoWrap.classList.toggle('d-none', !transferencia);
    codigo.required = transferencia;
  };

  entrega.addEventListener('change', actualizarEntrega);
  pago.addEventListener('change', actualizarPago);
  telefono.addEventListener('input', () => {
    telefono.value = telefono.value.replace(/\D/g, '').slice(0, 9);
  });

  document.getElementById('btnContinuarCompra').addEventListener('click', () => {
    errorEl.classList.add('d-none');
    const instancia = bootstrap.Offcanvas.getOrCreateInstance(offcanvas);
    offcanvas.addEventListener('hidden.bs.offcanvas', () => {
      cfActualizarTotalCheckout();
      modal.show();
    }, { once: true });
    instancia.hide();
  });

  document.getElementById('carritoLineas').addEventListener('click', event => {
    const boton = event.target.closest('[data-carrito-accion]');
    if (!boton) return;
    cfCambiarCantidadCarrito(Number(boton.dataset.productoId), boton.dataset.carritoAccion);
  });

  form.addEventListener('submit', async event => {
    event.preventDefault();
    event.stopPropagation();
    errorEl.classList.add('d-none');
    const sesion = typeof cfGetSesionCliente === 'function' ? cfGetSesionCliente() : null;
    if (!sesion || !sesion.id) {
      window.location.href = '/login';
      return;
    }
    if (!form.checkValidity()) {
      form.classList.add('was-validated');
      return;
    }

    const items = cfLeerCarrito();
    if (!items.length) {
      errorEl.textContent = 'El carrito está vacío.';
      errorEl.classList.remove('d-none');
      return;
    }
    const pedido = {
      items: items.map(item => ({ productoId: item.id, cantidad: item.cantidad })),
      tipoEntrega: entrega.value,
      direccion: direccion.value.trim() || null,
      telefono: telefono.value.trim(),
      metodoPago: pago.value,
      codigoOperacion: codigo.value.trim() || null,
      nota: document.getElementById('checkoutNota').value.trim() || null
    };

    const botonEnviar = document.getElementById('btnConfirmarPedido');
    botonEnviar.disabled = true;
    try {
      const creado = await cfApi('/api/pedidos', { method: 'POST', body: pedido });
      cfGuardarCarrito([]);
      cfRenderizarCarrito();
      form.reset();
      form.classList.remove('was-validated');
      actualizarEntrega();
      actualizarPago();
      modal.hide();
      document.getElementById('pedidoCreadoMensaje').textContent =
        `Tu pedido #${creado.id} fue registrado por ${cfDineroCarrito(creado.total)}.`;
      const mensaje = `Hola Casa Forno, registré el pedido #${creado.id} por ${cfDineroCarrito(creado.total)}.`;
      document.getElementById('pedidoWhatsApp').href =
        `https://wa.me/${CF_WHATSAPP_PEDIDOS}?text=${encodeURIComponent(mensaje)}`;
      bootstrap.Modal.getOrCreateInstance(document.getElementById('pedidoCreadoModal')).show();
    } catch (error) {
      if (error.status === 401) {
        window.location.href = '/login';
        return;
      }
      errorEl.textContent = cfTextoError(error);
      errorEl.classList.remove('d-none');
    } finally {
      botonEnviar.disabled = false;
    }
  });

  actualizarEntrega();
  actualizarPago();
}

document.addEventListener('DOMContentLoaded', function () {
  cfRenderizarCarrito();
  if (!cfCarritoPreparado) {
    cfPrepararCheckout();
    cfCarritoPreparado = true;
  }
});
