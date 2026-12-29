package ec.pediruta.seguridad;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Usuarios de demostración (solo la primera vez, con la tabla vacía).
 * Los choferes tienen las mismas placas que la flota y el simulador GPS.
 * En producción estas claves se cambiarían al primer ingreso.
 */
@Slf4j
@Component
public class DatosUsuarios implements CommandLineRunner {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder claves;

    public DatosUsuarios(UsuarioRepository usuarios, PasswordEncoder claves) {
        this.usuarios = usuarios;
        this.claves = claves;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (usuarios.count() > 0) {
            return;
        }
        String admin = claves.encode("admin123");
        String bodega = claves.encode("bodega123");
        String chofer = claves.encode("chofer123");
        String cliente = claves.encode("cliente123");
        List<Usuario> lista = List.of(
                new Usuario("admin", admin, "Administración PediRuta", Rol.ADMIN, null),
                new Usuario("bodega", bodega, "Bodega Central", Rol.BODEGA, null),
                new Usuario("juan", chofer, "Juan Pérez", Rol.CHOFER, "PBA-1234"),
                new Usuario("ana", chofer, "Ana Toapanta", Rol.CHOFER, "PBC-5678"),
                new Usuario("luis", chofer, "Luis Mora", Rol.CHOFER, "PBD-9012"),
                new Usuario("carlos", chofer, "Carlos Vera", Rol.CHOFER, "PBE-3456"),
                new Usuario("tienda", cliente, "Tienda La Esquina", Rol.CLIENTE, null),
                new Usuario("despensa", cliente, "Despensa El Ahorro", Rol.CLIENTE, null));
        usuarios.saveAll(lista);
        log.info("Usuarios de demostración creados: {}", lista.size());
    }
}
