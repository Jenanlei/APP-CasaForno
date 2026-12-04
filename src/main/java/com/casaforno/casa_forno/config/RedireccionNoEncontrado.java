package com.casaforno.casa_forno.config;

import java.net.URI;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Si el usuario escribe una URL que no existe (por ejemplo /administrador),
 * lo mandamos a su página principal en lugar de mostrar el error 404.
 * Las rutas /api/** siguen respondiendo 404 en JSON.
 */
@ControllerAdvice
public class RedireccionNoEncontrado {

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<?> noEncontrado(HttpServletRequest request, Authentication authentication) {
        if (request.getRequestURI().startsWith("/api/")) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "Recurso no encontrado"));
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(RutasPorRol.inicio(authentication)))
                .build();
    }
}
