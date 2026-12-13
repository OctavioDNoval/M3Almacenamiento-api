package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;

public record ResumenMcp(
        long clientesActivos,
        long clientesConDeuda,
        BigDecimal deudaTotal,
        BigDecimal cobradoEsteMes,
        long bauleras,
        long baulerasOcupadas,
        long baulerasDisponibles,
        BigDecimal porcentajeOcupacion,
        BigDecimal facturacionMensual
) {
}
