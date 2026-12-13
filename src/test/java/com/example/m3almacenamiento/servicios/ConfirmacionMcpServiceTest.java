package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.configuracion.audit.MarcaClaude;
import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfirmacionMcpServiceTest {
    private final AtomicInteger ejecuciones = new AtomicInteger();
    private final AtomicReference<String> deuda = new AtomicReference<>("debe $ 100");
    private ConfirmacionMcpService service;

    @BeforeEach
    void setUp() {
        MarcaClaude marca = mock(MarcaClaude.class);
        when(marca.ejecutar(any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get());
        service = new ConfirmacionMcpService(marca, mock(PlatformTransactionManager.class));
        entrarComo("juan@m3.local");
    }

    @AfterEach
    void salir() {
        SecurityContextHolder.clearContext();
    }

    private void entrarComo(String email) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null));
    }

    private String preparar() {
        return service.preparar(new OperacionMcp(
                () -> new OperacionMcp.Vista("Pago", List.of(deuda.get()), List.of()),
                () -> "hecho " + ejecuciones.incrementAndGet())).codigo();
    }

    @Test
    void prepararNoEjecutaYRepetirElCodigoNoDuplica() {
        String codigo = preparar();
        assertThat(ejecuciones).hasValue(0);

        assertThat(service.confirmar(codigo).resultado()).isEqualTo("hecho 1");
        assertThat(service.confirmar(codigo).resultado()).startsWith("Ya estaba hecho").endsWith("hecho 1");
        assertThat(ejecuciones).hasValue(1);
    }

    @Test
    void siLosDatosCambiaronNoEjecuta() {
        String codigo = preparar();
        deuda.set("debe $ 50");

        assertThatThrownBy(() -> service.confirmar(codigo)).isInstanceOf(IllegalInputValues.class)
                .hasMessageContaining("cambiaron");
        assertThat(ejecuciones).hasValue(0);
    }

    @Test
    void elCodigoEsDeQuienLoPidioYVence() {
        String codigo = preparar();

        entrarComo("otro@m3.local");
        assertThatThrownBy(() -> service.confirmar(codigo)).isInstanceOf(IllegalInputValues.class);

        entrarComo("juan@m3.local");
        service.setReloj(Clock.offset(Clock.systemUTC(), ConfirmacionMcpService.VIGENCIA.plus(Duration.ofMinutes(1))));
        assertThatThrownBy(() -> service.confirmar(codigo)).isInstanceOf(IllegalInputValues.class);
        assertThatThrownBy(() -> service.confirmar("inventado")).isInstanceOf(IllegalInputValues.class);
        assertThat(ejecuciones).hasValue(0);
    }
}
