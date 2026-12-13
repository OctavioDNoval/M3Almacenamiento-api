package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.util.List;

public record PaginaMcp<T>(
        List<T> resultados,
        int pagina,
        int totalPaginas,
        long totalResultados
) {
}
