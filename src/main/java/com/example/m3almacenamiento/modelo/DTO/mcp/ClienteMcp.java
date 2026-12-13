package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ClienteMcp(
        UUID idCliente,
        String nombre,
        String dni,
        String email,
        String telefono,
        String rol,
        String estado,
        BigDecimal deuda,
        List<String> bauleras
) {
}
