package ec.pediruta.seguridad;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Usuario del sistema. La contraseña NUNCA se guarda: solo su hash BCrypt
 * (si alguien roba la base, no puede leer las claves).
 */
@Entity
@Table(name = "usuario")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String usuario;

    @Column(name = "clave_hash", nullable = false, length = 100)
    private String claveHash;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    /** Solo para choferes: el camión que maneja. */
    @Column(length = 10)
    private String placa;

    @Column(nullable = false)
    private boolean activo = true;

    public Usuario(String usuario, String claveHash, String nombre, Rol rol, String placa) {
        this.usuario = usuario.trim().toLowerCase();
        this.claveHash = claveHash;
        this.nombre = nombre;
        this.rol = rol;
        this.placa = placa;
    }
}
