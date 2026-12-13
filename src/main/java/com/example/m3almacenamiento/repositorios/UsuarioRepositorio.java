package com.example.m3almacenamiento.repositorios;

import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.modelo.entidad.Baulera;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {
    Boolean existsByEmail(String email);
    Boolean existsByDni(String dni);

    Optional<Usuario> findByEmail(String email);

    @Query("SELECT u FROM Usuario u WHERE " +
            "LOWER(u.nombreCompleto) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')) ")
    Page<Usuario> findBySearch(@Param("search") String search, Pageable pageable);

    Optional<Usuario> findByIdPublico(UUID id);

    boolean existsByIdPublico(UUID idPublico);

    void deleteByIdPublico(UUID idPublico);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Usuario u SET u.deudaAcumulada = COALESCE(u.deudaAcumulada, 0) + :monto WHERE u.idUsuario = :idUsuario")
    void sumarDeuda(@Param("idUsuario") Long idUsuario, @Param("monto") BigDecimal monto);

    @Query("SELECT u FROM Usuario u WHERE " +
            "(LOWER(u.nombreCompleto) LIKE LOWER(CONCAT('%', :texto, '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', :texto, '%')) OR " +
            "u.dni LIKE CONCAT('%', :texto, '%') OR " +
            "u.telefono LIKE CONCAT('%', :texto, '%')) AND " +
            "(:soloConDeuda = false OR u.deudaAcumulada > 0) AND " +
            "(:estado IS NULL OR u.estado = :estado)")
    Page<Usuario> buscarParaMcp(@Param("texto") String texto,
                                @Param("soloConDeuda") boolean soloConDeuda,
                                @Param("estado") ESTADO_USUARIO estado,
                                Pageable pageable);
}
