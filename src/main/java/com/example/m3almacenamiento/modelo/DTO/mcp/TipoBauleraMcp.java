package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;

public record TipoBauleraMcp(
        String nombre,
        String descripcion,
        BigDecimal precioMensual,
        long total,
        long disponibles
) {
}
