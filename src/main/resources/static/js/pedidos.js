function escaparPedido(texto) {
  const reemplazos = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  return String(texto == null ? '' : texto).replace(/[&<>"']/g, caracter => reemplazos[caracter]);
}

function formatoFechaPedido(fecha) {
  return fecha ? new Date(fecha).toLocaleString('es-PE', { dateStyle: 'medium', timeStyle: 'short' }) : '';
}

document.addEventListener('DOMContentLoaded', async function () {
  const contenedor = document.getElementById('misPedidos');
  if (!contenedor) return;
  try {
    const pedidos = await cfApi('/api/pedidos/mis');
    if (!pedidos.length) {
      contenedor.innerHTML = '<div class="alert alert-light border">Aún no tienes pedidos. Explora nuestra carta para empezar.</div>';
      return;
    }
    contenedor.innerHTML = pedidos.map(pedido => `
      <article class="card mb-3 shadow-sm">
        <div class="card-body">
          <div class="d-flex flex-wrap justify-content-between gap-2 mb-3">
            <div>
              <h2 class="h5 mb-1">Pedido #${pedido.id}</h2>
              <p class="small text-muted mb-0">${escaparPedido(formatoFechaPedido(pedido.fecha))}</p>
            </div>
            <span class="badge text-bg-warning align-self-start">${escaparPedido(pedido.estado)}</span>
          </div>
          <ul class="list-unstyled mb-3">
            ${pedido.detalles.map(detalle => `<li>${detalle.cantidad} × ${escaparPedido(detalle.nombreProducto)} — S/ ${(Number(detalle.precioUnitario) * detalle.cantidad).toFixed(2)}</li>`).join('')}
          </ul>
          <div class="small text-muted">
            <p class="mb-1">${pedido.tipoEntrega === 'DELIVERY' ? `Delivery: ${escaparPedido(pedido.direccion)}` : 'Recojo en el local'}</p>
            <p class="mb-1">Pago: ${['YAPE_PLIN', 'YAPE', 'PLIN'].includes(pedido.metodoPago) ? 'Yape / Plin' : 'Efectivo'}${pedido.pagoConfirmado ? ' (confirmado)' : ''}</p>
            ${pedido.nota ? `<p class="mb-0">Nota: ${escaparPedido(pedido.nota)}</p>` : ''}
          </div>
          <div class="border-top mt-3 pt-3 text-end fw-bold">Total: S/ ${Number(pedido.total).toFixed(2)}</div>
        </div>
      </article>
    `).join('');
  } catch (error) {
    contenedor.innerHTML = `<div class="alert alert-danger">${escaparPedido(cfTextoError(error))}</div>`;
  }
});
