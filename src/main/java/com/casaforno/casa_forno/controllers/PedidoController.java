package com.casaforno.casa_forno.controllers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.casaforno.casa_forno.models.DetallePedido;
import com.casaforno.casa_forno.models.EstadoPedido;
import com.casaforno.casa_forno.models.MetodoPago;
import com.casaforno.casa_forno.models.Pedido;
import com.casaforno.casa_forno.models.Producto;
import com.casaforno.casa_forno.models.TipoEntrega;
import com.casaforno.casa_forno.models.Usuario;
import com.casaforno.casa_forno.repositories.PedidoRepository;
import com.casaforno.casa_forno.repositories.ProductoRepository;
import com.casaforno.casa_forno.repositories.UsuarioRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/pedidos")
public class PedidoController {
    private static final BigDecimal TARIFA_DELIVERY = new BigDecimal("2.00");

    private final PedidoRepository pedidos;
    private final ProductoRepository productos;
    private final UsuarioRepository usuarios;

    public PedidoController(PedidoRepository pedidos, ProductoRepository productos, UsuarioRepository usuarios) {
        this.pedidos = pedidos;
        this.productos = productos;
        this.usuarios = usuarios;
    }

    public record ItemPedidoRequest(
            @NotNull(message = "Selecciona un producto") Long productoId,
            @NotNull(message = "Indica la cantidad") @Min(value = 1, message = "La cantidad mínima es 1")
            @Max(value = 20, message = "La cantidad máxima por producto es 20") Integer cantidad) {}

    public record CrearPedidoRequest(
            @NotEmpty(message = "Agrega al menos un producto al carrito") List<@Valid ItemPedidoRequest> items,
            @NotNull(message = "Selecciona el tipo de entrega") TipoEntrega tipoEntrega,
            @Size(max = 250, message = "La dirección no puede superar 250 caracteres") String direccion,
            @NotBlank(message = "El teléfono es obligatorio")
            @Pattern(regexp = "^9\\d{8}$", message = "Ingresa un celular de 9 dígitos que empiece con 9") String telefono,
            @NotNull(message = "Selecciona el método de pago") MetodoPago metodoPago,
            @Size(max = 100, message = "El código de operación no puede superar 100 caracteres") String codigoOperacion,
            @Size(max = 500, message = "La nota no puede superar 500 caracteres") String nota) {}

    public record DetallePedidoResponse(
            Long productoId, String nombreProducto, Integer cantidad, BigDecimal precioUnitario) {}

    public record PedidoResponse(
            Long id, LocalDateTime fecha, EstadoPedido estado, TipoEntrega tipoEntrega, String direccion,
            String telefono, MetodoPago metodoPago, String codigoOperacion, boolean pagoConfirmado,
            String estadoPago, String nota, BigDecimal total, String cliente, String correoCliente,
            List<DetallePedidoResponse> detalles) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENTE')")
    @Transactional
    public PedidoResponse crear(@Valid @RequestBody CrearPedidoRequest request, Authentication authentication) {
        Usuario usuario = usuarios.findByCorreoIgnoreCase(authentication.getName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión no corresponde a un usuario válido"));

        if (request.tipoEntrega() == TipoEntrega.DELIVERY
                && (request.direccion() == null || request.direccion().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La dirección es obligatoria para delivery");
        }
        if (request.metodoPago() == MetodoPago.YAPE_PLIN
                && (request.codigoOperacion() == null || request.codigoOperacion().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa el código de operación de Yape o Plin");
        }
        if (request.metodoPago() != MetodoPago.YAPE_PLIN && request.metodoPago() != MetodoPago.EFECTIVO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un método de pago disponible");
        }

        Set<Long> ids = new HashSet<>();
        for (ItemPedidoRequest item : request.items()) {
            if (!ids.add(item.productoId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No repitas productos en el carrito");
            }
        }
        Map<Long, Producto> disponibles = productos.findAllById(ids).stream()
                .filter(Producto::isVisible)
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        if (disponibles.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Uno o más productos ya no están disponibles. Actualiza el carrito e inténtalo de nuevo.");
        }

        Pedido pedido = new Pedido();
        pedido.setUsuario(usuario);
        pedido.setCorreoCliente(usuario.getCorreo());
        pedido.setNombreCliente(usuario.getNombre());
        pedido.setTelefonoCliente(request.telefono());
        pedido.setFecha(LocalDateTime.now());
        pedido.setEstado(EstadoPedido.PENDIENTE);
        pedido.setTipoEntrega(request.tipoEntrega());
        pedido.setDireccion(request.tipoEntrega() == TipoEntrega.DELIVERY ? request.direccion().trim() : null);
        pedido.setTelefono(request.telefono());
        pedido.setMetodoPago(request.metodoPago());
        pedido.setCodigoOperacion(request.metodoPago() == MetodoPago.YAPE_PLIN
                ? request.codigoOperacion().trim() : null);
        pedido.setPagoConfirmado(false);
        pedido.setEstadoPago("PENDIENTE");
        pedido.setNota(request.nota() == null || request.nota().isBlank() ? null : request.nota().trim());

        BigDecimal total = BigDecimal.ZERO;
        for (ItemPedidoRequest item : request.items()) {
            Producto producto = disponibles.get(item.productoId());
            DetallePedido detalle = new DetallePedido();
            detalle.setPedido(pedido);
            detalle.setProducto(producto);
            detalle.setNombreProducto(producto.getNombre());
            detalle.setCantidad(item.cantidad());
            detalle.setPrecioUnitario(producto.getPrecio());
            detalle.setSubtotal(producto.getPrecio().multiply(BigDecimal.valueOf(item.cantidad())));
            pedido.getDetalles().add(detalle);
            total = total.add(detalle.getSubtotal());
        }
        if (request.tipoEntrega() == TipoEntrega.DELIVERY) {
            total = total.add(TARIFA_DELIVERY);
        }
        pedido.setTotal(total.setScale(2, RoundingMode.HALF_UP));
        return respuesta(pedidos.save(pedido));
    }

    @GetMapping("/mis")
    @PreAuthorize("hasRole('CLIENTE')")
    @Transactional(readOnly = true)
    public List<PedidoResponse> misPedidos(Authentication authentication) {
        Usuario usuario = usuarios.findByCorreoIgnoreCase(authentication.getName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión no corresponde a un usuario válido"));
        return pedidos.findByUsuarioIdOrderByFechaDesc(usuario.getId()).stream().map(PedidoController::respuesta).toList();
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<PedidoResponse> listar() {
        return pedidos.findAllByOrderByFechaDesc().stream().map(PedidoController::respuesta).toList();
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public PedidoResponse cambiarEstado(@PathVariable Long id, @RequestParam EstadoPedido estado) {
        if (estado == EstadoPedido.PAGADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PAGADO es un estado histórico y no se puede asignar");
        }
        Pedido pedido = buscar(id);
        pedido.setEstado(estado);
        return respuesta(pedido);
    }

    @PatchMapping("/{id}/pago")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public PedidoResponse cambiarPago(@PathVariable Long id, @RequestParam boolean confirmado) {
        Pedido pedido = buscar(id);
        pedido.setPagoConfirmado(confirmado);
        pedido.setEstadoPago(confirmado ? "CONFIRMADO" : "PENDIENTE");
        return respuesta(pedido);
    }

    private Pedido buscar(Long id) {
        return pedidos.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
    }

    private static PedidoResponse respuesta(Pedido pedido) {
        List<DetallePedidoResponse> detalles = pedido.getDetalles().stream()
                .map(detalle -> new DetallePedidoResponse(
                        detalle.getProducto() == null ? null : detalle.getProducto().getId(),
                        detalle.getNombreProducto(), detalle.getCantidad(), detalle.getPrecioUnitario()))
                .toList();
        Usuario usuario = pedido.getUsuario();
        return new PedidoResponse(
                pedido.getId(), pedido.getFecha(), pedido.getEstado(), pedido.getTipoEntrega(), pedido.getDireccion(),
                pedido.getTelefono(), pedido.getMetodoPago(), pedido.getCodigoOperacion(), pedido.isPagoConfirmado(),
                pedido.getEstadoPago(), pedido.getNota(), pedido.getTotal(), pedido.getNombreCliente(),
                pedido.getCorreoCliente(), detalles);
    }
}
