package com.casaforno.casa_forno.controllers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.casaforno.casa_forno.config.RutasPorRol;
import com.casaforno.casa_forno.models.Rol;
import com.casaforno.casa_forno.models.Usuario;
import com.casaforno.casa_forno.repositories.UsuarioRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api")
public class UsuarioController {

    private final UsuarioRepository repo;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final PasswordEncoder passwordEncoder;

    public UsuarioController(
            UsuarioRepository repo,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            PasswordEncoder passwordEncoder) {
        this.repo = repo;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public record LoginRequest(
            @NotBlank(message = "El correo es obligatorio") String correo,
            @NotBlank(message = "La contraseña es obligatoria") String clave) {}

    public record CambioRolRequest(
            @NotNull(message = "Elige un rol") Rol rol) {}

    /** rol = rol real de la cuenta; modo = rol con el que está navegando ahora (null si el admin aún no elige). */
    public record SesionResponse(Long id, String nombre, String correo, Rol rol, Rol modo) {}

    // ---------- Registro (siempre crea un CLIENTE) ----------

    @PostMapping("/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("permitAll()")
    public Usuario registrar(@Valid @RequestBody Usuario datos) {
        String correo = datos.getCorreo().trim().toLowerCase();
        if (repo.findByCorreoIgnoreCase(correo).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una cuenta registrada con ese correo.");
        }
        // BCrypt solo admite hasta 72 bytes
        if (datos.getClave().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña es demasiado larga.");
        }
        datos.setId(null);
        datos.setCorreo(correo);
        datos.setRol(Rol.CLIENTE);   // nadie se registra como ADMIN desde la API
        datos.setClave(passwordEncoder.encode(datos.getClave()));   // se guarda cifrada
        return repo.save(datos);
    }

    // ---------- Iniciar sesión ----------

    @PostMapping("/auth/login")
    @PreAuthorize("permitAll()")
    public SesionResponse login(
            @Valid @RequestBody LoginRequest req,
            HttpServletRequest request,
            HttpServletResponse response) {
        String correo = req.correo().trim().toLowerCase();
        try {
            // Aquí Spring Security compara la contraseña con el hash BCrypt de MySQL
            authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(correo, req.clave()));
        } catch (AuthenticationException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos");
        }

        Usuario usuario = repo.findByCorreoIgnoreCase(correo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos"));

        if (request.getSession(false) != null) {
            request.changeSessionId();   // evita fijación de sesión
        }
        // Cliente: entra directo como CLIENTE. Administrador: todavía no tiene rol activo (debe elegir en /rol).
        Rol modo = usuario.getRol() == Rol.ADMIN ? null : Rol.CLIENTE;
        guardarSesion(usuario, modo, request, response);
        return new SesionResponse(usuario.getId(), usuario.getNombre(), usuario.getCorreo(), usuario.getRol(), modo);
    }

    // ---------- El administrador elige / cambia el rol con el que navega ----------

    @PostMapping("/auth/rol")
    @PreAuthorize("hasAuthority('CAMBIAR_ROL')")
    public SesionResponse elegirRol(
            @Valid @RequestBody CambioRolRequest req,
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response) {
        Usuario usuario = repo.findByCorreoIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión no corresponde a un usuario válido"));
        if (usuario.getRol() != Rol.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tu cuenta no puede cambiar de rol");
        }
        guardarSesion(usuario, req.rol(), request, response);
        return new SesionResponse(usuario.getId(), usuario.getNombre(), usuario.getCorreo(), usuario.getRol(), req.rol());
    }

    // ---------- Datos de la sesión actual (para mostrar el nombre en pantalla) ----------

    @GetMapping("/auth/me")
    public SesionResponse me(Authentication authentication) {
        Usuario usuario = repo.findByCorreoIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión no corresponde a un usuario válido"));
        Rol modo = null;
        if (RutasPorRol.tiene(authentication, "ROLE_ADMIN")) {
            modo = Rol.ADMIN;
        } else if (RutasPorRol.tiene(authentication, "ROLE_CLIENTE")) {
            modo = Rol.CLIENTE;
        }
        return new SesionResponse(usuario.getId(), usuario.getNombre(), usuario.getCorreo(), usuario.getRol(), modo);
    }

    /** Guarda en la sesión UN solo rol activo (modo) y, si la cuenta es ADMIN, el permiso de cambiar de rol. */
    private void guardarSesion(Usuario usuario, Rol modo, HttpServletRequest request, HttpServletResponse response) {
        List<GrantedAuthority> autoridades = new ArrayList<>();
        if (modo != null) {
            autoridades.add(new SimpleGrantedAuthority("ROLE_" + modo.name()));
        }
        if (usuario.getRol() == Rol.ADMIN) {
            autoridades.add(new SimpleGrantedAuthority(RutasPorRol.CAMBIAR_ROL));
        }
        Authentication autenticacion = UsernamePasswordAuthenticationToken
                .authenticated(usuario.getCorreo(), null, autoridades);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(autenticacion);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

}
