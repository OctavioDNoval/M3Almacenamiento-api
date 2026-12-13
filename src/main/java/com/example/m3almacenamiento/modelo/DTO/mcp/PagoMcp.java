package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PagoMcp(
        UUID idCliente,
        String cliente,
        BigDecimal monto,
        LocalDate fecha,
        UUID idPago,
        boolean anulado
) {
}
