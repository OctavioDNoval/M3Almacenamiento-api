package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;

public record PagosMcp(
        BigDecimal montoTotal,
        PaginaMcp<PagoMcp> pagos
) {
}
