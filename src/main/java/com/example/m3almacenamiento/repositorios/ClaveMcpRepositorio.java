package com.example.m3almacenamiento.repositorios;

import com.example.m3almacenamiento.modelo.entidad.ClaveMcp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ClaveMcpRepositorio extends JpaRepository<ClaveMcp, Long> {
    @Query("SELECT c FROM ClaveMcp c JOIN FETCH c.usuario WHERE c.hashClave = :hash")
    Optional<ClaveMcp> findByHashConUsuario(@Param("hash") String hash);

    Optional<ClaveMcp> findByUsuario_Email(String email);
}
