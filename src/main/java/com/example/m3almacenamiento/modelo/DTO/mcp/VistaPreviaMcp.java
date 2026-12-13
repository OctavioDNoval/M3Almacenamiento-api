package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.util.List;

public record VistaPreviaMcp(
        String codigo,
        String resumen,
        List<String> detalle,
        List<String> avisos,
        String siguientePaso
) {
}
