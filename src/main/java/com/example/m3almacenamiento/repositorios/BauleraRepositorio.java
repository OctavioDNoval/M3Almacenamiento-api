package com.example.m3almacenamiento.repositorios;

import com.example.m3almacenamiento.modelo.entidad.Baulera;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BauleraRepositorio extends JpaRepository<Baulera, Long> {
    Boolean existsByNroBaulera(String nroBaulera);
    List<Baulera> findByUsuarioAsignado_IdUsuario(Long idUsuario);
    Optional<Baulera> findByNroBaulera(String nroBaulera);

    Optional<Baulera> findByIdPublico(UUID idPublico);

    @Query(value = "SELECT * FROM baulera b WHERE b.estado_baulera = 'disponible'", nativeQuery = true)
    List<Baulera> findAllDisponible();

    @Query("SELECT DISTINCT b FROM Baulera b " +
            "LEFT JOIN FETCH b.usuarioAsignado " +
            "LEFT JOIN FETCH b.tipoBaulera " +
            "WHERE b.estadoBaulera = 'ocupada'")
    List<Baulera> findAllOcupadas();

    @Query(value = "select max(cast(b.nroBaulera as integer)) from Baulera b")
    Optional<Integer> findMaxNroBauleraAsInteger();

    @Query(value = "SELECT * FROM baulera WHERE CAST(nro_baulera AS UNSIGNED) BETWEEN 1 AND 32", nativeQuery = true)
    List<Baulera> findAllSemiAdmin();

    @Query("SELECT b FROM Baulera b " +
            "LEFT JOIN b.usuarioAsignado u " +
            "LEFT JOIN b.tipoBaulera t " +
            "WHERE LOWER(b.nroBaulera) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(u.nombreCompleto) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(t.tipoBauleraNombre) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<Baulera> findBySearch(@Param("search") String search, Pageable pageable);

    boolean existsByIdPublico(UUID idPublico);

    List<Baulera> findByUsuarioAsignado_IdPublico(UUID usuarioAsignadoIdPublico);

    @Query("SELECT b FROM Baulera b LEFT JOIN b.tipoBaulera t WHERE " +
            "(:numero IS NULL OR b.nroBaulera = :numero) AND " +
            "(:tipo IS NULL OR LOWER(t.tipoBauleraNombre) LIKE LOWER(CONCAT('%', :tipo, '%'))) AND " +
            "(:estado IS NULL OR b.estadoBaulera = :estado) " +
            "ORDER BY CAST(b.nroBaulera AS integer), b.nroBaulera")
    Page<Baulera> buscarParaMcp(@Param("numero") String numero,
                                @Param("tipo") String tipo,
                                @Param("estado") ESTADO_BAULERA estado,
                                Pageable pageable);

    long countByTipoBaulera_IdTipoBaulera(Long idTipoBaulera);

    long countByTipoBaulera_IdTipoBauleraAndEstadoBaulera(Long idTipoBaulera, ESTADO_BAULERA estado);

    long countByEstadoBaulera(ESTADO_BAULERA estado);
}
