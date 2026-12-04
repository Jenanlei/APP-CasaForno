package com.casaforno.casa_forno.controllers;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.casaforno.casa_forno.config.RutasPorRol;

/**
 * Páginas del sitio. El atributo "inicioUrl" solo se envía cuando hay sesión:
 * historial.js lo usa para que el botón "atrás" deje al usuario en su página principal.
 */
@Controller
public class HomeController {

    // ---------- Páginas públicas (sin sesión) ----------

    @GetMapping({"/", "/index"})
    public String inicio(Authentication authentication) {
        if (RutasPorRol.haySesion(authentication)) {
            return "redirect:" + RutasPorRol.inicio(authentication);
        }
        return "index";
    }

    @GetMapping("/categoria")
    public String categoria(@RequestParam(name = "cat", required = false) String cat,
            Authentication authentication, Model model) {
        if (RutasPorRol.tiene(authentication, "ROLE_CLIENTE")) {
            String destino = "/cliente/categoria";
            if (cat != null) {
                destino += "?cat=" + URLEncoder.encode(cat, StandardCharsets.UTF_8);
            }
            return "redirect:" + destino;
        }
        if (RutasPorRol.haySesion(authentication)) {
            return "redirect:" + RutasPorRol.inicio(authentication);
        }
        model.addAttribute("cat", cat);
        return "categoria";
    }

    @GetMapping("/login")
    public String login(Authentication authentication) {
        if (RutasPorRol.haySesion(authentication)) {
            return "redirect:" + RutasPorRol.inicio(authentication);
        }
        return "login";
    }

    // ---------- Zona de cliente (CLIENTE o ADMIN en modo cliente) ----------

    @GetMapping("/cliente/index")
    public String inicioCliente(Model model) {
        model.addAttribute("clienteView", true);
        model.addAttribute("inicioUrl", "/cliente/index");
        return "index";
    }

    @GetMapping("/cliente/categoria")
    public String categoriaCliente(@RequestParam(name = "cat", required = false) String cat, Model model) {
        model.addAttribute("cat", cat);
        model.addAttribute("clienteView", true);
        model.addAttribute("inicioUrl", "/cliente/index");
        return "categoria";
    }

    @GetMapping("/cliente/pedidos")
    public String pedidosCliente(Model model) {
        model.addAttribute("clienteView", true);
        model.addAttribute("inicioUrl", "/cliente/index");
        return "cliente/pedidos";
    }

    // ---------- Administrador ----------

    /** Paso 2 del administrador: elegir con qué rol ingresa (o cambiar de rol). */
    @GetMapping("/rol")
    public String rol(Model model) {
        model.addAttribute("inicioUrl", "/rol");
        return "rol";
    }

    /** /admin solo redirige a la primera sección del panel. */
    @GetMapping("/admin")
    public String admin() {
        return "redirect:/admin/index";
    }

    // Cada sección del panel tiene su propia URL: /admin/index, /admin/productos, ...
    @GetMapping("/admin/index")
    public String adminInicio(Model model) {
        return panel("inicio", model);
    }

    @GetMapping("/admin/productos")
    public String adminProductos(Model model) {
        return panel("productos", model);
    }

    @GetMapping("/admin/categorias")
    public String adminCategorias(Model model) {
        return panel("categorias", model);
    }

    @GetMapping("/admin/reservas")
    public String adminReservas(Model model) {
        return panel("reservas", model);
    }

    @GetMapping("/admin/pedidos")
    public String adminPedidos(Model model) {
        return panel("pedidos", model);
    }

    private String panel(String seccion, Model model) {
        model.addAttribute("seccion", seccion);
        model.addAttribute("inicioUrl", "/admin/index");
        return "admin";
    }

}
