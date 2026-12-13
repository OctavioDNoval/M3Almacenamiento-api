package com.example.m3almacenamiento.modelo.DTO.mcp;

import java.util.List;
import java.util.function.Supplier;

/**
 * Cambio pedido desde Claude. La vista se calcula al preparar y otra vez al confirmar:
 * si dio distinto, los datos cambiaron en el medio y no se ejecuta.
 */
public record OperacionMcp(Supplier<Vista> vista, Supplier<String> ejecucion) {

    public record Vista(String resumen, List<String> detalle, List<String> avisos) {
    }
}
