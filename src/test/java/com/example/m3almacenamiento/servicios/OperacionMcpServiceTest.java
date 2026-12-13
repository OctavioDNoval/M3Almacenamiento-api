package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp.Vista;
import com.example.m3almacenamiento.modelo.DTO.request.RemitoManualRequest;
import com.example.m3almacenamiento.modelo.entidad.Baulera;
import com.example.m3almacenamiento.modelo.entidad.Pago;
import com.example.m3almacenamiento.modelo.entidad.TipoBaulera;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import com.example.m3almacenamiento.modelo.enumerados.ROL;
import com.example.m3almacenamiento.repositorios.BauleraRepositorio;
import com.example.m3almacenamiento.repositorios.PagoRepositorio;
import com.example.m3almacenamiento.repositorios.RemitoRepositorio;
import com.example.m3almacenamiento.repositorios.UsuarioRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperacionMcpServiceTest {
    private static final String ID = "cliente";

    @Mock ConsultaMcpService consultas;
    @Mock UsuarioService usuarioService;
    @Mock BauleraService bauleraService;
    @Mock PagoService pagoService;
    @Mock RemitoService remitoService;
    @Mock UsuarioRepositorio usuarioRepositorio;
    @Mock BauleraRepositorio bauleraRepositorio;
    @Mock PagoRepositorio pagoRepositorio;
    @Mock RemitoRepositorio remitoRepositorio;
    @InjectMocks OperacionMcpService service;

    private Usuario ana;

    @BeforeEach
    void setUp() {
        ana = Usuario.builder().nombreCompleto("Ana").email("ana@x.com").deudaAcumulada(new BigDecimal("45000.00")).build();
        ana.setBauleras(List.of(baulera("12", ESTADO_BAULERA.ocupada, ana)));
        lenient().when(consultas.buscarUsuario(ID)).thenReturn(ana);
    }

    private Baulera baulera(String numero, ESTADO_BAULERA estado, Usuario cliente) {
        Baulera b = Baulera.builder().nroBaulera(numero).estadoBaulera(estado).usuarioAsignado(cliente)
                .tipoBaulera(TipoBaulera.builder().precioMensual(45000.0).build()).build();
        lenient().when(bauleraRepositorio.findByNroBaulera(numero)).thenReturn(Optional.of(b));
        return b;
    }

    private Vista pago(String monto) {
        return service.pago(ID, new BigDecimal(monto)).vista().get();
    }

    @Test
    void pagoNormalMuestraLaDeudaAntesYDespuesSinAvisos() {
        Vista vista = pago("15000");

        assertThat(vista.detalle()).containsExactly("Ana (ana@x.com, la baulera 12)", "Hoy debe $ 45.000", "Después del pago debe $ 30.000");
        assertThat(vista.avisos()).isEmpty();
        verifyNoInteractions(usuarioService);
    }

    @Test
    void pagoPorElTotalExactoNoAvisaPeroUnPesoMasSi() {
        assertThat(pago("45000").avisos()).isEmpty();
        assertThat(pago("45001").avisos()).singleElement().asString().contains("supera lo que debe").contains("$ 1 a favor");
    }

    @Test
    void pagoIgualElMismoDiaAvisaPosibleDuplicado() {
        when(pagoRepositorio.countByUsuario_IdPublicoAndMontoPagadoAndFechaPagoAndFechaAnulacionIsNull(any(), any(), any()))
                .thenReturn(1L);

        assertThat(pago("15000").avisos()).singleElement().asString().contains("POSIBLE DUPLICADO");
    }

    @Test
    void montosInvalidosSeRechazanAlPreparar() {
        for (String monto : List.of("0", "-5", "100.50", "99999999999")) {
            assertThatThrownBy(() -> pago(monto)).isInstanceOf(IllegalInputValues.class);
        }
        assertThatThrownBy(() -> service.pago(ID, null)).isInstanceOf(IllegalInputValues.class);
    }

    @Test
    void noSeAnulaDosVeces() {
        Pago pago = Pago.builder().usuario(ana).montoPagado(new BigDecimal("15000")).build();
        when(pagoRepositorio.findByIdPublico(pago.getIdPublico())).thenReturn(Optional.of(pago));
        String id = pago.getIdPublico().toString();

        assertThat(service.anularPago(id).vista().get().detalle()).contains("Después de anularlo debe $ 60.000");

        pago.setFechaAnulacion(LocalDateTime.now());
        assertThatThrownBy(() -> service.anularPago(id).vista().get()).isInstanceOf(IllegalInputValues.class);
    }

    @Test
    void soloSeAsignanBaulerasLibres() {
        baulera("12", ESTADO_BAULERA.ocupada, ana);
        baulera("13", ESTADO_BAULERA.mantenimiento, null);
        baulera("14", ESTADO_BAULERA.disponible, null);
        baulera("15", ESTADO_BAULERA.reservada, null);

        assertThatThrownBy(() -> service.asignarBauleras(ID, List.of("12")).vista().get()).hasMessageContaining("ocupada por Ana");
        assertThatThrownBy(() -> service.asignarBauleras(ID, List.of("13")).vista().get()).hasMessageContaining("mantenimiento");
        Vista vista = service.asignarBauleras(ID, List.of("14", "15", "14")).vista().get();
        assertThat(vista.detalle()).anyMatch(d -> d.startsWith("Se suman $ 90.000 por mes"));
        assertThat(vista.avisos()).singleElement().asString().contains("15 está reservada");
    }

    @Test
    void bajaAvisaLaDeudaYNoTocaUsuariosDelPanel() {
        assertThat(service.darDeBaja(ID).vista().get().avisos()).containsExactly("Ana todavía debe $ 45.000");

        ana.setRol(ROL.ADMIN);
        assertThatThrownBy(() -> service.darDeBaja(ID).vista().get()).isInstanceOf(IllegalInputValues.class);
    }

    @Test
    void altaLimpiaLosDatosYAvisaNombresParecidos() {
        when(usuarioRepositorio.buscarParaMcp(any(), anyBoolean(), any(), any())).thenReturn(new PageImpl<>(List.of(ana)));

        Vista vista = service.clienteNuevo(" Ana ", "30.123.456", "ana2@x.com", "(011) 4444-5555").vista().get();

        assertThat(vista.detalle()).contains("DNI: 30123456", "Teléfono: 01144445555");
        assertThat(vista.avisos()).singleElement().asString().contains("ana@x.com");
        assertThatThrownBy(() -> service.clienteNuevo("Ana", "", "a@x.com", null)).hasMessageContaining("DNI");
        assertThatThrownBy(() -> service.clienteNuevo("Ana", "30123456", "sinmail", null)).hasMessageContaining("email");
    }

    @Test
    void remitoUsaBaulerasYDeudaDelClienteYSeGuarda() {
        when(remitoRepositorio.buscarParaMcp(any(), any(), any())).thenReturn(Page.empty());
        var operacion = service.remito(ID, "2026-12", new BigDecimal("20000"), null, null);

        assertThat(operacion.vista().get().detalle()).contains("Deuda anterior: $ 45.000", "Total del remito: $ 65.000");
        operacion.ejecucion().get();

        ArgumentCaptor<RemitoManualRequest> pedido = ArgumentCaptor.forClass(RemitoManualRequest.class);
        verify(remitoService).crearRemitoManual(pedido.capture());
        assertThat(pedido.getValue().isGuardar()).isTrue();
        assertThat(pedido.getValue().getBauleras()).containsExactly("12");
    }

    @Test
    void remitoAvisaLasBaulerasQueNoSonDelCliente() {
        when(remitoRepositorio.buscarParaMcp(any(), any(), any())).thenReturn(Page.empty());
        baulera("7", ESTADO_BAULERA.disponible, null);
        baulera("9", ESTADO_BAULERA.ocupada, Usuario.builder().nombreCompleto("Beto").build());

        Vista vista = service.remito(ID, "2026-12", new BigDecimal("20000"), List.of("12", "7", "9"), null).vista().get();

        assertThat(vista.avisos()).containsExactly(
                "La baulera 7 no es de Ana: no la tiene nadie. Preguntá si va igual en el remito",
                "La baulera 9 no es de Ana: es de Beto. Preguntá si va igual en el remito");
    }
}
