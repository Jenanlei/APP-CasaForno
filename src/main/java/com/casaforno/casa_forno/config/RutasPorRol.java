package com.casaforno.casa_forno.config;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * Ayuda para saber a qué página debe ir cada usuario según su sesión.
 *
 * Cómo se guarda el rol en la sesión:
 *  - CLIENTE            -> autoridad ROLE_CLIENTE
 *  - ADMIN (sin elegir) -> solo CAMBIAR_ROL (debe pasar por /rol)
 *  - ADMIN (modo admin) -> ROLE_ADMIN + CAMBIAR_ROL
 *  - ADMIN (modo cliente)-> ROLE_CLIENTE + CAMBIAR_ROL
 * Así, en cada momento la sesión tiene UN solo rol activo y las reglas del
 * SecurityFilterChain bloquean por URL el rol que no está activo.
 */
public final class RutasPorRol {

    public static final String CAMBIAR_ROL = "CAMBIAR_ROL";

    private RutasPorRol() {
    }

    public static boolean haySesion(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    public static boolean tiene(Authentication authentication, String autoridad) {
        return haySesion(authentication) && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(autoridad));
    }

    /** Página principal que le corresponde a quien tiene esta sesión. */
    public static String inicio(Authentication authentication) {
        if (!haySesion(authentication)) {
            return "/";
        }
        if (tiene(authentication, "ROLE_ADMIN")) {
            return "/admin/index";
        }
        if (tiene(authentication, "ROLE_CLIENTE")) {
            return "/cliente/index";
        }
        if (tiene(authentication, CAMBIAR_ROL)) {
            return "/rol";
        }
        return "/";
    }
}
