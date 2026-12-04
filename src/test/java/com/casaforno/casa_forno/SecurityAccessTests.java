package com.casaforno.casa_forno;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.casaforno.casa_forno.models.Rol;
import com.casaforno.casa_forno.models.Usuario;
import com.casaforno.casa_forno.repositories.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAccessTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // ---------- Sin sesión: las páginas protegidas mandan al login ----------

    @Test
    void anonymousUserIsRedirectedToLoginForAdminView() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void anonymousUserIsRedirectedToLoginForClientView() throws Exception {
        mockMvc.perform(get("/cliente/index"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void anonymousApiRequestReceivesUnauthorizedStatus() throws Exception {
        mockMvc.perform(get("/api/reservas"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pedidos"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousUnknownUrlGoesToHome() throws Exception {
        mockMvc.perform(get("/administrador"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    // ---------- Cliente ----------

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientIsRedirectedToClientHomeFromAdminView() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientUnknownUrlGoesToClientHome() throws Exception {
        mockMvc.perform(get("/administrador"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientVisitingPublicHomeGoesToClientHome() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientVisitingLoginGoesToClientHome() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCanOpenClientHome() throws Exception {
        mockMvc.perform(get("/cliente/index"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Casa Forno")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("meta name=\"_csrf\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("logoutClienteForm")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-inicio=\"/cliente/index\"")))
                .andExpect(header().string("Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCanOpenOrderHistoryView() throws Exception {
        mockMvc.perform(get("/cliente/pedidos"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Mis pedidos")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "class=\"btn btn-outline-warning\" href=\"/cliente/pedidos\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Contactanos"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("carritoOffcanvas")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"checkoutForm\" class=\"modal-content needs-validation\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Confirmar pedido")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("meta name=\"_csrf\"")));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCannotCreateCategories() throws Exception {
        mockMvc.perform(post("/api/categorias").with(csrf())
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCannotListAllOrders() throws Exception {
        mockMvc.perform(get("/api/pedidos"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCannotChooseRole() throws Exception {
        mockMvc.perform(post("/api/auth/rol").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- Administrador en modo administrador ----------

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorCanOpenAdminView() throws Exception {
        mockMvc.perform(get("/admin/index"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/productos"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/categorias"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/reservas"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/pedidos"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorCannotUseClientOrdersEndpoint() throws Exception {
        mockMvc.perform(get("/api/pedidos/mis"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminRootRedirectsToAdminIndex() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/index"));
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clientCannotOpenAdminSections() throws Exception {
        mockMvc.perform(get("/admin/productos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorIsRedirectedToAdminHomeFromClientView() throws Exception {
        mockMvc.perform(get("/cliente/index"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/index"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorVisitingPublicHomeStaysInAdminPanel() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/index"));
    }

    // ---------- Administrador que todavía no eligió rol ----------

    @Test
    @WithMockUser(authorities = "CAMBIAR_ROL")
    void administratorWithoutRoleMustChooseOne() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rol"));
        mockMvc.perform(get("/rol"))
                .andExpect(status().isOk());
    }

    // ---------- Login real con BCrypt y cambio de rol en el servidor ----------

    @Test
    @Transactional
    void successfulLoginPersistsClientSession() throws Exception {
        String correo = "security-" + UUID.randomUUID() + "@example.test";
        String clave = "cliente123";
        crearUsuario(correo, clave, Rol.CLIENTE);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"" + clave + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        Assertions.assertNotNull(session);
        mockMvc.perform(get("/cliente/index").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    @Test
    @Transactional
    void wrongPasswordIsRejected() throws Exception {
        String correo = "security-" + UUID.randomUUID() + "@example.test";
        crearUsuario(correo, "cliente123", Rol.CLIENTE);

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"incorrecta\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void administratorChoosesRoleAndCannotUseTheOtherOne() throws Exception {
        String correo = "admin-" + UUID.randomUUID() + "@example.test";
        String clave = "admin12345";
        crearUsuario(correo, clave, Rol.ADMIN);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"" + clave + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        Assertions.assertNotNull(session);

        // Aún sin rol elegido: debe pasar por /rol
        mockMvc.perform(get("/admin").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rol"));

        // Elige modo ADMIN: entra al panel y NO puede abrir la zona de cliente
        mockMvc.perform(post("/api/auth/rol").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"ADMIN\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/productos").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/cliente/index").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/index"));

        // Cambia a modo CLIENTE: ahora NO puede abrir el panel por URL
        mockMvc.perform(post("/api/auth/rol").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"CLIENTE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/cliente/index").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cliente/index"));
    }

    private void crearUsuario(String correo, String clave, Rol rol) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Usuario de prueba");
        usuario.setCorreo(correo);
        usuario.setClave(passwordEncoder.encode(clave));   // en MySQL la clave va cifrada con BCrypt
        usuario.setRol(rol);
        usuarios.save(usuario);
    }
}
