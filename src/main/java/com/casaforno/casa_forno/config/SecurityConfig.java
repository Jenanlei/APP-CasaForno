package com.casaforno.casa_forno.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import com.casaforno.casa_forno.repositories.UsuarioRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Busca al usuario en MySQL para comprobar su contraseña al iniciar sesión. */
    @Bean
    UserDetailsService userDetailsService(UsuarioRepository usuarios) {
        return correo -> usuarios.findByCorreoIgnoreCase(correo)
                .map(usuario -> User.withUsername(usuario.getCorreo())
                        .password(usuario.getClave())
                        .roles(usuario.getRol().name())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
    }

    /** Las contraseñas se guardan cifradas con BCrypt, nunca en texto plano. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository) throws Exception {
        http
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                        .requireExplicitSave(true))
                .authorizeHttpRequests(authorize -> authorize
                        // Páginas y recursos públicos
                        .requestMatchers("/", "/index", "/categoria", "/login", "/error",
                                "/css/**", "/js/**", "/img/**", "/favicon.ico",
                                "/api/auth/login", "/api/usuarios").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categorias", "/api/categorias/**",
                                "/api/productos", "/api/productos/**").permitAll()
                        // Solo el administrador que entró en modo ADMIN
                        .requestMatchers("/admin", "/admin/**", "/api/categorias", "/api/categorias/**",
                                "/api/productos", "/api/productos/**").hasRole("ADMIN")
                        // Elegir / cambiar el rol: solo cuentas de administrador
                        .requestMatchers("/rol", "/api/auth/rol").hasAuthority(RutasPorRol.CAMBIAR_ROL)
                        // Reservas
                        .requestMatchers(HttpMethod.POST, "/api/reservas").hasRole("CLIENTE")
                        .requestMatchers("/api/reservas", "/api/reservas/**").hasRole("ADMIN")
                        // Pedidos: las reglas específicas de CLIENTE deben preceder la regla del panel ADMIN.
                        .requestMatchers(HttpMethod.POST, "/api/pedidos").hasRole("CLIENTE")
                        .requestMatchers(HttpMethod.GET, "/api/pedidos/mis").hasRole("CLIENTE")
                        .requestMatchers("/api/pedidos", "/api/pedidos/**").hasRole("ADMIN")
                        // Zona de cliente (también para un administrador en modo cliente)
                        .requestMatchers("/cliente", "/cliente/**").hasRole("CLIENTE")
                        .requestMatchers("/api/**").authenticated()

                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            if (request.getRequestURI().startsWith("/api/")) {
                                response.sendError(401, "Inicia sesión para continuar");
                            } else {
                                response.sendRedirect("/login");
                            }
                        })
                        
                        .accessDeniedHandler((request, response, exception) -> {
                            if (request.getRequestURI().startsWith("/api/")) {
                                response.sendError(403, "No tienes permiso para esta operación");
                                return;
                            }
                            response.sendRedirect(RutasPorRol.inicio(
                                    SecurityContextHolder.getContext().getAuthentication()));
                        }))
                .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
                .formLogin(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.cacheControl(cache -> {}));

        return http.build();
    }
}
