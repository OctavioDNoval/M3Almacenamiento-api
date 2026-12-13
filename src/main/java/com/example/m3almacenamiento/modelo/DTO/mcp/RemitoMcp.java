package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RemitoMcp(
        UUID idCliente,
        String cliente,
        String periodo,
        LocalDate fechaEmision,
        String bauleras,
        BigDecimal importePeriodo,
        BigDecimal deudaAnterior,
        BigDecimal total
) {
}
