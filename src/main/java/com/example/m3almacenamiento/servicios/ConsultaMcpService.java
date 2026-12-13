package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.excepciones.ResourceNotFoundException;
import com.example.m3almacenamiento.modelo.DTO.mcp.*;
import com.example.m3almacenamiento.modelo.DTO.response.DashBoardResponse;
import com.example.m3almacenamiento.modelo.entidad.*;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.repositorios.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Consultas de solo lectura que usa el conector de Claude. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ConsultaMcpService {
    static final int TAMANIO_PAGINA = 25;
    private static final int ULTIMOS = 5;

    private final UsuarioRepositorio usuarioRepositorio;
    private final BauleraRepositorio bauleraRepositorio;
    private final TipoBauleraRepositorio tipoBauleraRepositorio;
    private final PagoRepositorio pagoRepositorio;
    private final RemitoRepositorio remitoRepositorio;
    private final DashBoardService dashBoardService;

    public PaginaMcp<ClienteMcp> buscarClientes(String texto, Boolean soloConDeuda, ESTADO_USUARIO estado, Integer pagina) {
        boolean conDeuda = Boolean.TRUE.equals(soloConDeuda);
        Sort orden = conDeuda
                ? Sort.by(Sort.Direction.DESC, "deudaAcumulada").and(Sort.by("idUsuario"))
                : Sort.by("nombreCompleto", "idUsuario");
        String buscado = texto == null ? "" : texto.trim();
        return paginar(usuarioRepositorio.buscarParaMcp(buscado, conDeuda, estado, pagina(pagina, orden)), this::aCliente);
    }

    public ClienteDetalleMcp verCliente(String idCliente) {
        Usuario usuario = buscarUsuario(idCliente);
        Pageable ultimosPagos = PageRequest.of(0, ULTIMOS, Sort.by(Sort.Direction.DESC, "idPago"));
        Pageable ultimosRemitos = PageRequest.of(0, ULTIMOS, Sort.by(Sort.Direction.DESC, "idRemito"));
        List<BauleraMcp> bauleras = usuario.getBauleras().stream().map(this::aBaulera).toList();
        // Igual que el cobro mensual: solo cuentan las ocupadas
        BigDecimal montoMensual = usuario.getBauleras().stream()
                .filter(b -> b.getEstadoBaulera() == ESTADO_BAULERA.ocupada)
                .map(b -> precio(b.getTipoBaulera()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ClienteDetalleMcp(
                aCliente(usuario),
                montoMensual,
                bauleras,
                pagoRepositorio.buscarParaMcp(usuario.getIdPublico(), null, null, ultimosPagos).map(this::aPago).getContent(),
                remitoRepositorio.buscarParaMcp(usuario.getIdPublico(), null, ultimosRemitos).map(this::aRemito).getContent()
        );
    }

    public PaginaMcp<BauleraMcp> buscarBauleras(String numero, String tipo, ESTADO_BAULERA estado, Integer pagina) {
        // El orden (numérico) lo define la query
        return paginar(bauleraRepositorio.buscarParaMcp(
                vacioANull(numero), vacioANull(tipo), estado, pagina(pagina, Sort.unsorted())), this::aBaulera);
    }

    public List<TipoBauleraMcp> listarTipos() {
        return tipoBauleraRepositorio.findAll(Sort.by("tipoBauleraNombre")).stream()
                .map(t -> new TipoBauleraMcp(
                        t.getTipoBauleraNombre(),
                        t.getDescripcion(),
                        precio(t),
                        bauleraRepositorio.countByTipoBaulera_IdTipoBaulera(t.getIdTipoBaulera()),
                        bauleraRepositorio.countByTipoBaulera_IdTipoBauleraAndEstadoBaulera(
                                t.getIdTipoBaulera(), ESTADO_BAULERA.disponible)))
                .toList();
    }

    public PagosMcp listarPagos(String idCliente, String desde, String hasta, Integer pagina) {
        UUID id = idOpcional(idCliente);
        LocalDate fechaDesde = fecha(desde);
        LocalDate fechaHasta = fecha(hasta);
        if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            throw new IllegalInputValues("La fecha 'desde' es posterior a 'hasta'");
        }
        Sort orden = Sort.by(Sort.Direction.DESC, "fechaPago", "idPago");
        return new PagosMcp(
                pagoRepositorio.sumarParaMcp(id, fechaDesde, fechaHasta),
                paginar(pagoRepositorio.buscarParaMcp(id, fechaDesde, fechaHasta, pagina(pagina, orden)), this::aPago));
    }

    public PaginaMcp<RemitoMcp> listarRemitos(String idCliente, String mes, Integer pagina) {
        Sort orden = Sort.by(Sort.Direction.DESC, "idRemito");
        return paginar(remitoRepositorio.buscarParaMcp(
                idOpcional(idCliente), periodo(mes), pagina(pagina, orden)), this::aRemito);
    }

    public ResumenMcp resumen() {
        DashBoardResponse dashboard = dashBoardService.obtenerDashBoard();
        var bauleras = dashboard.getEstadisticasBauleras();
        var usuarios = dashboard.getEstadisticasUsuarios();
        return new ResumenMcp(
                usuarios.getUsuariosActivos(),
                usuarios.getUsuariosConDeuda(),
                usuarios.getDeudaTotal(),
                pagoRepositorio.sumarParaMcp(null, LocalDate.now().withDayOfMonth(1), LocalDate.now()),
                bauleras.getTotalBauleras(),
                bauleras.getBaulerasOcupadas(),
                // El dashboard cuenta como disponibles también las reservadas y en mantenimiento
                bauleraRepositorio.countByEstadoBaulera(ESTADO_BAULERA.disponible),
                bauleras.getPorcentajeOcupacion(),
                bauleras.getValorMensualTotalOcupadas());
    }

    public Usuario buscarUsuario(String idCliente) {
        UUID id = idOpcional(idCliente);
        if (id == null) {
            throw new IllegalInputValues("Falta idCliente. Buscalo con buscar_clientes");
        }
        return usuarioRepositorio.findByIdPublico(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe un cliente con ese id. Buscalo con buscar_clientes"));
    }

    private UUID idOpcional(String id) {
        if (vacioANull(id) == null) {
            return null;
        }
        try {
            return UUID.fromString(id.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalInputValues("idCliente no es válido. Usá el idCliente que devuelve buscar_clientes");
        }
    }

    private LocalDate fecha(String valor) {
        if (vacioANull(valor) == null) {
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalInputValues("La fecha '" + valor + "' no es válida. Formato: yyyy-MM-dd");
        }
    }

    // Los remitos guardan el período como texto: "Noviembre 2026"
    private String periodo(String mes) {
        if (vacioANull(mes) == null) {
            return null;
        }
        try {
            return RemitoService.nombrePeriodo(YearMonth.parse(mes.trim()));
        } catch (DateTimeParseException e) {
            throw new IllegalInputValues("El mes '" + mes + "' no es válido. Formato: yyyy-MM");
        }
    }

    private Pageable pagina(Integer pagina, Sort orden) {
        if (pagina != null && pagina < 1) {
            throw new IllegalInputValues("La página empieza en 1");
        }
        return PageRequest.of(pagina == null ? 0 : pagina - 1, TAMANIO_PAGINA, orden);
    }

    private <E, D> PaginaMcp<D> paginar(Page<E> page, Function<E, D> mapeo) {
        return new PaginaMcp<>(page.map(mapeo).getContent(), page.getNumber() + 1, page.getTotalPages(), page.getTotalElements());
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static BigDecimal ceroSiNull(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static BigDecimal precio(TipoBaulera tipo) {
        return tipo == null || tipo.getPrecioMensual() == null
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(tipo.getPrecioMensual());
    }

    private ClienteMcp aCliente(Usuario u) {
        return new ClienteMcp(u.getIdPublico(), u.getNombreCompleto(), u.getDni(), u.getEmail(), u.getTelefono(),
                u.getRol().name(), u.getEstado().name(), ceroSiNull(u.getDeudaAcumulada()),
                u.getBauleras().stream().map(Baulera::getNroBaulera).toList());
    }

    private BauleraMcp aBaulera(Baulera b) {
        Usuario u = b.getUsuarioAsignado();
        TipoBaulera t = b.getTipoBaulera();
        return new BauleraMcp(b.getNroBaulera(), b.getEstadoBaulera().name(),
                t == null ? null : t.getTipoBauleraNombre(), precio(t),
                u == null ? null : u.getIdPublico(), u == null ? null : u.getNombreCompleto(),
                b.getObservaciones());
    }

    private PagoMcp aPago(Pago p) {
        return new PagoMcp(p.getUsuario().getIdPublico(), p.getUsuario().getNombreCompleto(), p.getMontoPagado(), p.getFechaPago(),
                p.getIdPublico(), p.getFechaAnulacion() != null);
    }

    private RemitoMcp aRemito(Remito r) {
        BigDecimal deudaAnterior = ceroSiNull(r.getDeudaAnterior());
        // Mismo criterio que el PDF: el total no baja de 0
        BigDecimal total = r.getImporteTotal().add(deudaAnterior).max(BigDecimal.ZERO);
        return new RemitoMcp(r.getUsuario().getIdPublico(), r.getUsuario().getNombreCompleto(), r.getPeriodo(),
                r.getFechaEmision(), r.getBaulerasString(), r.getImporteTotal(), deudaAnterior, total);
    }
}
