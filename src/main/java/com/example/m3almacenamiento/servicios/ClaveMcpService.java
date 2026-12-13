package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.ResourceNotFoundException;
import com.example.m3almacenamiento.modelo.DTO.response.ClaveMcpResponse;
import com.example.m3almacenamiento.modelo.entidad.ClaveMcp;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.modelo.enumerados.ROL;
import com.example.m3almacenamiento.repositorios.ClaveMcpRepositorio;
import com.example.m3almacenamiento.repositorios.UsuarioRepositorio;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
@Transactional
@RequiredArgsConstructor
public class ClaveMcpService {
    static final String PREFIJO = "m3_";
    // Evita una escritura en la base por cada llamada de Claude
    private static final Duration INTERVALO_ULTIMO_USO = Duration.ofMinutes(5);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ClaveMcpRepositorio claveMcpRepositorio;
    private final UsuarioRepositorio usuarioRepositorio;

    @Transactional(readOnly = true)
    public ClaveMcpResponse obtenerEstado(String email) {
        return claveMcpRepositorio.findByUsuario_Email(email)
                .map(c -> new ClaveMcpResponse(true, null, c.getFechaCreacion(), c.getUltimoUso()))
                .orElseGet(() -> new ClaveMcpResponse(false, null, null, null));
    }

    /** Genera la clave del usuario. Si ya tenía una, deja de funcionar. */
    public ClaveMcpResponse generar(String email) {
        Usuario usuario = usuarioRepositorio.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        byte[] aleatorio = new byte[32];
        RANDOM.nextBytes(aleatorio);
        String clave = PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(aleatorio);

        ClaveMcp entidad = claveMcpRepositorio.findByUsuario_Email(email)
                .orElseGet(() -> ClaveMcp.builder().usuario(usuario).build());
        entidad.setHashClave(hash(clave));
        entidad.setFechaCreacion(LocalDateTime.now());
        entidad.setUltimoUso(null);
        claveMcpRepositorio.save(entidad);

        return new ClaveMcpResponse(true, clave, entidad.getFechaCreacion(), null);
    }

    public void revocar(String email) {
        claveMcpRepositorio.findByUsuario_Email(email).ifPresent(claveMcpRepositorio::delete);
    }

    /**
     * Email del dueño de la clave, si es válida. El rol y el estado se miran en cada llamada:
     * dar de baja a un administrador también corta su Claude.
     */
    public Optional<String> autenticar(String clave) {
        if (clave == null || !clave.startsWith(PREFIJO)) {
            return Optional.empty();
        }
        Optional<ClaveMcp> encontrada = claveMcpRepositorio.findByHashConUsuario(hash(clave))
                .filter(c -> c.getUsuario().getRol() == ROL.ADMIN)
                .filter(c -> c.getUsuario().getEstado() == ESTADO_USUARIO.activo);
        encontrada.ifPresent(this::registrarUso);
        return encontrada.map(c -> c.getUsuario().getEmail());
    }

    private void registrarUso(ClaveMcp clave) {
        LocalDateTime ahora = LocalDateTime.now();
        if (clave.getUltimoUso() == null || clave.getUltimoUso().plus(INTERVALO_ULTIMO_USO).isBefore(ahora)) {
            clave.setUltimoUso(ahora);
        }
    }

    // SHA-256 alcanza: la clave tiene 256 bits al azar, no es una contraseña elegida por una persona
    static String hash(String clave) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
