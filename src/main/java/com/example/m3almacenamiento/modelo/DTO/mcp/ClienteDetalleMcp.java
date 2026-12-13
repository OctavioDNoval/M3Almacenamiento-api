package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.math.BigDecimal;
import java.util.List;

public record ClienteDetalleMcp(
        ClienteMcp cliente,
        BigDecimal montoMensual,
        List<BauleraMcp> bauleras,
        List<PagoMcp> ultimosPagos,
        List<RemitoMcp> ultimosRemitos
) {
}
