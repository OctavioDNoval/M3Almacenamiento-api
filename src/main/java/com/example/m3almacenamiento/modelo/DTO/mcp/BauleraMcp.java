package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;
import java.util.UUID;

public record BauleraMcp(
        String numero,
        String estado,
        String tipo,
        BigDecimal precioMensual,
        UUID idCliente,
        String cliente,
        String observaciones
) {
}
