package com.casaforno.casa_forno.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.casaforno.casa_forno.models.Usuario;
import com.casaforno.casa_forno.repositories.UsuarioRepository;

/**
 * Al arrancar, cifra con BCrypt las contraseñas que aún estén en texto plano.
 * Es seguro ejecutarla muchas veces: las que ya están cifradas ($2a$, $2b$...) no se tocan.
 */
@Component
public class MigracionClaves implements ApplicationRunner {

    private final UsuarioRepository repo;
    private final PasswordEncoder encoder;

    public MigracionClaves(UsuarioRepository repo, PasswordEncoder encoder) {
        this.repo = repo;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Usuario usuario : repo.findAll()) {
            String clave = usuario.getClave();
            if (clave == null || clave.startsWith("$2")) {
                continue;
            }
            try {
                usuario.setClave(encoder.encode(clave));
                repo.save(usuario);
                System.out.println("[Seguridad] Contraseña cifrada para " + usuario.getCorreo());
            } catch (RuntimeException ex) {
                System.out.println("[Seguridad] No se pudo cifrar la contraseña de "
                        + usuario.getCorreo() + ": " + ex.getMessage());
            }
        }
    }
}
