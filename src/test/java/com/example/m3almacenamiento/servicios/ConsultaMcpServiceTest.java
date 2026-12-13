package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.modelo.DTO.mcp.ClienteDetalleMcp;
import com.example.m3almacenamiento.modelo.entidad.*;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import com.example.m3almacenamiento.repositorios.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsultaMcpServiceTest {
    @Mock UsuarioRepositorio usuarioRepositorio;
    @Mock BauleraRepositorio bauleraRepositorio;
    @Mock TipoBauleraRepositorio tipoBauleraRepositorio;
    @Mock PagoRepositorio pagoRepositorio;
    @Mock RemitoRepositorio remitoRepositorio;
    @Mock DashBoardService dashBoardService;
    @InjectMocks ConsultaMcpService service;

    private Usuario ana;

    @BeforeEach
    void setUp() {
        ana = Usuario.builder().nombreCompleto("Ana").deudaAcumulada(new BigDecimal("-60000")).build();
    }

    private Baulera baulera(String numero, ESTADO_BAULERA estado) {
        TipoBaulera tipo = TipoBaulera.builder().tipoBauleraNombre("Mediana").precioMensual(45000.0).build();
        return Baulera.builder().nroBaulera(numero).estadoBaulera(estado).tipoBaulera(tipo).usuarioAsignado(ana).build();
    }

    @Test
    void fichaSumaSoloBaulerasOcupadasYElRemitoNoBajaDeCero() {
        ana.setBauleras(List.of(baulera("1", ESTADO_BAULERA.ocupada), baulera("2", ESTADO_BAULERA.reservada)));
        Remito remito = Remito.builder().usuario(ana).periodo("Noviembre 2026")
                .importeTotal(new BigDecimal("45000")).deudaAnterior(new BigDecimal("-60000")).build();
        when(usuarioRepositorio.findByIdPublico(ana.getIdPublico())).thenReturn(Optional.of(ana));
        when(pagoRepositorio.buscarParaMcp(any(), any(), any(), any())).thenReturn(Page.empty());
        when(remitoRepositorio.buscarParaMcp(any(), any(), any())).thenReturn(new PageImpl<>(List.of(remito)));

        ClienteDetalleMcp ficha = service.verCliente(ana.getIdPublico().toString());

        assertThat(ficha.cliente().deuda()).isEqualByComparingTo("-60000");
        assertThat(ficha.montoMensual()).isEqualByComparingTo("45000");
        assertThat(ficha.ultimosRemitos().get(0).total()).isEqualByComparingTo("0");
    }

    @Test
    void elMesDelRemitoSeTraduceAlTextoGuardado() {
        when(remitoRepositorio.buscarParaMcp(any(), any(), any())).thenReturn(Page.empty());

        service.listarRemitos(null, "2026-11", null);

        verify(remitoRepositorio).buscarParaMcp(isNull(), eq("Noviembre 2026"), any());
    }

    @Test
    void datosInvalidosExplicanComoCorregirlos() {
        assertThatThrownBy(() -> service.verCliente("Juan"))
                .isInstanceOf(IllegalInputValues.class).hasMessageContaining("buscar_clientes");
        assertThatThrownBy(() -> service.listarPagos(null, "01/11/2026", null, null))
                .isInstanceOf(IllegalInputValues.class).hasMessageContaining("yyyy-MM-dd");
        assertThatThrownBy(() -> service.listarPagos(null, "2026-11-30", "2026-11-01", null))
                .isInstanceOf(IllegalInputValues.class);
        assertThatThrownBy(() -> service.buscarBauleras(null, null, null, 0))
                .isInstanceOf(IllegalInputValues.class);
    }
}
