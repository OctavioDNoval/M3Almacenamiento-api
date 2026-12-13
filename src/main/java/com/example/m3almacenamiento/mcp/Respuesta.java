package com.example.m3almacenamiento.mcp;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.excepciones.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

@Slf4j
final class Respuesta {
    private Respuesta() {
    }

    // Spring AI le manda a Claude el mensaje de la excepción: solo dejamos pasar los que escribimos nosotros
    static <T> T ejecutar(String mensajeDeFalla, Supplier<T> pedido) {
        try {
            return pedido.get();
        } catch (IllegalInputValues | ResourceNotFoundException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Error en un pedido del conector de Claude", e);
            throw new IllegalStateException(mensajeDeFalla);
        }
    }
}
