package com.example.m3almacenamiento.modelo.DTO.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;

/** {@code clave} solo viene al generarla; después no se puede recuperar. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ClaveMcpResponse(
        boolean activa,
        String clave,
        LocalDateTime fechaCreacion,
        LocalDateTime ultimoUso
) {
}
