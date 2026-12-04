package com.casaforno.casa_forno;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.casaforno.casa_forno.models.Categoria;
import com.casaforno.casa_forno.models.Producto;
import com.casaforno.casa_forno.models.Rol;
import com.casaforno.casa_forno.models.Usuario;
import com.casaforno.casa_forno.repositories.CategoriaRepository;
import com.casaforno.casa_forno.repositories.ProductoRepository;
import com.casaforno.casa_forno.repositories.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
class PedidoControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private ProductoRepository productos;

    @Test
    @Transactional
    void orderCalculatesTotalFromDatabasePriceAndAddsDeliveryFee() throws Exception {
        String correo = "pedido-" + UUID.randomUUID() + "@example.test";
        Usuario usuario = crearUsuario(correo);
        Producto producto = crearProducto("Producto visible", true);

        mockMvc.perform(post("/api/pedidos")
                        .with(user(correo).roles("CLIENTE"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productoId": %d, "cantidad": 2, "precio": 0.01}],
                                  "tipoEntrega": "DELIVERY",
                                  "direccion": "Calle 1",
                                  "telefono": "987654321",
                                  "metodoPago": "EFECTIVO"
                                }
                                """.formatted(producto.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(22.0))
                .andExpect(jsonPath("$.detalles[0].precioUnitario").value(10.0))
                .andExpect(jsonPath("$.cliente").value(usuario.getNombre()));

        mockMvc.perform(get("/api/pedidos/mis").with(user(correo).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cliente").value(usuario.getNombre()));
    }

    @Test
    @Transactional
    void orderRejectsProductsThatAreNotVisible() throws Exception {
        String correo = "pedido-" + UUID.randomUUID() + "@example.test";
        crearUsuario(correo);
        Producto producto = crearProducto("Producto oculto", false);

        mockMvc.perform(post("/api/pedidos")
                        .with(user(correo).roles("CLIENTE"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productoId": %d, "cantidad": 1}],
                                  "tipoEntrega": "RECOJO",
                                  "telefono": "987654321",
                                  "metodoPago": "EFECTIVO"
                                }
                                """.formatted(producto.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void administratorCanListOrdersIncludingLegacyStates() throws Exception {
        mockMvc.perform(get("/api/pedidos").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    private Usuario crearUsuario(String correo) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Cliente de prueba");
        usuario.setCorreo(correo);
        usuario.setClave("clave-de-prueba");
        usuario.setRol(Rol.CLIENTE);
        return usuarios.save(usuario);
    }

    private Producto crearProducto(String nombre, boolean visible) {
        Categoria categoria = new Categoria();
        categoria.setSlug("prueba-" + UUID.randomUUID());
        categoria.setNombre("Categoría prueba");
        categoria = categorias.save(categoria);

        Producto producto = new Producto();
        producto.setNombre(nombre);
        producto.setPrecio(new BigDecimal("10.00"));
        producto.setVisible(visible);
        producto.setCategoria(categoria);
        return productos.save(producto);
    }
}
