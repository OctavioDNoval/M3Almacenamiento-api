package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.modelo.DTO.response.ClaveMcpResponse;
import com.example.m3almacenamiento.modelo.entidad.ClaveMcp;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.modelo.enumerados.ROL;
import com.example.m3almacenamiento.repositorios.ClaveMcpRepositorio;
import com.example.m3almacenamiento.repositorios.UsuarioRepositorio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClaveMcpServiceTest {
    private static final String EMAIL = "juan@m3.local";
    private static final String CLAVE = "m3_clave-de-prueba";

    @Mock ClaveMcpRepositorio claveMcpRepositorio;
    @Mock UsuarioRepositorio usuarioRepositorio;
    @InjectMocks ClaveMcpService service;

    private ClaveMcp claveDe(ROL rol, ESTADO_USUARIO estado) {
        Usuario dueno = Usuario.builder().email(EMAIL).rol(rol).estado(estado).build();
        ClaveMcp clave = ClaveMcp.builder().usuario(dueno).fechaCreacion(LocalDateTime.now()).build();
        when(claveMcpRepositorio.findByHashConUsuario(ClaveMcpService.hash(CLAVE))).thenReturn(Optional.of(clave));
        return clave;
    }

    @Test
    void guardaSoloElHashDeLaClave() {
        when(usuarioRepositorio.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder().email(EMAIL).build()));

        ClaveMcpResponse respuesta = service.generar(EMAIL);

        ArgumentCaptor<ClaveMcp> guardada = ArgumentCaptor.forClass(ClaveMcp.class);
        verify(claveMcpRepositorio).save(guardada.capture());
        assertThat(respuesta.clave()).startsWith("m3_").hasSizeGreaterThan(40);
        assertThat(guardada.getValue().getHashClave())
                .isEqualTo(ClaveMcpService.hash(respuesta.clave()))
                .doesNotContain(respuesta.clave());
    }

    @Test
    void generarDeNuevoReemplazaLaClaveAnterior() {
        Usuario dueno = Usuario.builder().email(EMAIL).build();
        ClaveMcp anterior = ClaveMcp.builder().idClaveMcp(7L).usuario(dueno).hashClave("viejo").build();
        when(usuarioRepositorio.findByEmail(EMAIL)).thenReturn(Optional.of(dueno));
        when(claveMcpRepositorio.findByUsuario_Email(EMAIL)).thenReturn(Optional.of(anterior));

        service.generar(EMAIL);

        verify(claveMcpRepositorio).save(anterior);
        assertThat(anterior.getHashClave()).isNotEqualTo("viejo");
    }

    @Test
    void elEstadoNuncaDevuelveLaClave() {
        when(claveMcpRepositorio.findByUsuario_Email(EMAIL))
                .thenReturn(Optional.of(ClaveMcp.builder().hashClave("x").fechaCreacion(LocalDateTime.now()).build()));

        ClaveMcpResponse estado = service.obtenerEstado(EMAIL);

        assertThat(estado.activa()).isTrue();
        assertThat(estado.clave()).isNull();
    }

    @Test
    void claveValidaIdentificaASuDuenoYRegistraElUso() {
        ClaveMcp clave = claveDe(ROL.ADMIN, ESTADO_USUARIO.activo);

        assertThat(service.autenticar(CLAVE)).contains(EMAIL);
        assertThat(clave.getUltimoUso()).isNotNull();
    }

    @Test
    void adminDadoDeBajaPierdeElAcceso() {
        claveDe(ROL.ADMIN, ESTADO_USUARIO.inactivo);
        assertThat(service.autenticar(CLAVE)).isEmpty();
    }

    @Test
    void quienDejoDeSerAdminPierdeElAcceso() {
        claveDe(ROL.SEMIADMIN, ESTADO_USUARIO.activo);
        assertThat(service.autenticar(CLAVE)).isEmpty();
    }

    @Test
    void unJwtNoSirveComoClave() {
        assertThat(service.autenticar("eyJhbGciOiJIUzI1NiJ9.x.y")).isEmpty();
        assertThat(service.autenticar(null)).isEmpty();
        verifyNoInteractions(claveMcpRepositorio);
    }
}
