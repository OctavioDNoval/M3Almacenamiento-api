package com.example.m3almacenamiento.repositorios;

import com.example.m3almacenamiento.modelo.entidad.Remito;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RemitoRepositorio extends JpaRepository<Remito, Long> {
    @Query("SELECT r FROM Remito r WHERE " +
            "LOWER(r.usuario.nombreCompleto) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(r.periodo) LIKE LOWER(CONCAT('%', :search, '%')) ")
    Page<Remito> findBySearch(@Param("search") String search, Pageable pageable);

    void deleteByUsuario(Usuario usuario);

    Optional<Remito> findByIdPublico(UUID id);

    @Query("SELECT r FROM Remito r WHERE " +
            "(:idCliente IS NULL OR r.usuario.idPublico = :idCliente) AND " +
            "(:periodo IS NULL OR LOWER(r.periodo) = LOWER(:periodo))")
    Page<Remito> buscarParaMcp(@Param("idCliente") UUID idCliente,
                               @Param("periodo") String periodo,
                               Pageable pageable);
}
