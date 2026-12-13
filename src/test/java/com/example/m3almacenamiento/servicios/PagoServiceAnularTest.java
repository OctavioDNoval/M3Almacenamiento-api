package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.modelo.DTO.mapeo.PagoMapper;
import com.example.m3almacenamiento.modelo.entidad.Pago;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import com.example.m3almacenamiento.repositorios.PagoRepositorio;
import com.example.m3almacenamiento.repositorios.UsuarioRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PagoServiceAnularTest {
    @Mock PagoRepositorio repositorio;
    @Mock PagoMapper pagoMapper;
    @Mock UsuarioRepositorio usuarioRepositorio;
    @InjectMocks PagoService service;

    private final Pago pago = Pago.builder().montoPagado(new BigDecimal("15000"))
            .usuario(Usuario.builder().idUsuario(7L).build()).build();

    @BeforeEach
    void setUp() {
        when(repositorio.findByIdPublico(pago.getIdPublico())).thenReturn(Optional.of(pago));
    }

    @Test
    void devuelveElMontoALaDeuda() {
        when(repositorio.anular(eq(pago.getIdPublico()), any())).thenReturn(1);

        service.anular(pago.getIdPublico());

        verify(usuarioRepositorio).sumarDeuda(7L, pago.getMontoPagado());
    }

    @Test
    void siYaEstabaAnuladoNoTocaLaDeuda() {
        when(repositorio.anular(eq(pago.getIdPublico()), any())).thenReturn(0);

        assertThatThrownBy(() -> service.anular(pago.getIdPublico())).isInstanceOf(IllegalInputValues.class);
        verifyNoInteractions(usuarioRepositorio);
    }
}
