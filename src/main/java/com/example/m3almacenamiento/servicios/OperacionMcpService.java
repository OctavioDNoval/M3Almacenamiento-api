package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.excepciones.ResourceNotFoundException;
import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp;
import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp.Vista;
import com.example.m3almacenamiento.modelo.DTO.request.RemitoManualRequest;
import com.example.m3almacenamiento.modelo.DTO.request.UsuarioRequest;
import com.example.m3almacenamiento.modelo.DTO.response.UsuarioResponse;
import com.example.m3almacenamiento.modelo.entidad.Baulera;
import com.example.m3almacenamiento.modelo.entidad.Pago;
import com.example.m3almacenamiento.modelo.entidad.Usuario;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.modelo.enumerados.ROL;
import com.example.m3almacenamiento.repositorios.BauleraRepositorio;
import com.example.m3almacenamiento.repositorios.PagoRepositorio;
import com.example.m3almacenamiento.repositorios.RemitoRepositorio;
import com.example.m3almacenamiento.repositorios.UsuarioRepositorio;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Arma los cambios que se pueden pedir desde Claude: qué mostrar antes y qué ejecutar después.
 * La escritura la hacen los mismos servicios que usa el panel.
 * Acá no se ejecuta nada: eso pasa en ConfirmacionMcpService, que abre la transacción.
 */
@Service
@RequiredArgsConstructor
public class OperacionMcpService {
    private final ConsultaMcpService consultas;
    private final UsuarioService usuarioService;
    private final BauleraService bauleraService;
    private final PagoService pagoService;
    private final RemitoService remitoService;
    private final UsuarioRepositorio usuarioRepositorio;
    private final BauleraRepositorio bauleraRepositorio;
    private final PagoRepositorio pagoRepositorio;
    private final RemitoRepositorio remitoRepositorio;

    public OperacionMcp pago(String idCliente, BigDecimal monto) {
        int pesos = montoEntero(monto);
        BigDecimal importe = BigDecimal.valueOf(pesos);
        return new OperacionMcp(() -> {
            Usuario cliente = consultas.buscarUsuario(idCliente);
            BigDecimal deuda = deuda(cliente);
            BigDecimal despues = deuda.subtract(importe);
            List<String> avisos = new ArrayList<>();
            long iguales = pagoRepositorio.countByUsuario_IdPublicoAndMontoPagadoAndFechaPagoAndFechaAnulacionIsNull(
                    cliente.getIdPublico(), importe, LocalDate.now());
            if (iguales > 0) {
                avisos.add("POSIBLE DUPLICADO: hoy ya hay " + (iguales == 1 ? "un pago" : iguales + " pagos")
                        + " de " + plata(importe) + " de este cliente. Preguntá si es otro pago o el mismo");
            }
            if (importe.compareTo(deuda.max(BigDecimal.ZERO)) > 0) {
                avisos.add("El pago supera lo que debe. Preguntá si el monto está bien: quedarían "
                        + plata(despues.negate()) + " a favor");
            }
            if (cliente.getEstado() == ESTADO_USUARIO.inactivo) {
                avisos.add(cliente.getNombreCompleto() + " está dado de baja");
            }
            return new Vista("Registrar un pago de " + plata(importe) + " de " + cliente.getNombreCompleto(),
                    List.of(identidad(cliente), "Hoy " + situacion(deuda), "Después del pago " + situacion(despues)),
                    avisos);
        }, () -> {
            UsuarioResponse cliente = usuarioService.reducirDeuda(consultas.buscarUsuario(idCliente).getIdPublico(), pesos);
            return "Pago de " + plata(importe) + " registrado. " + cliente.getNombreCompleto() + " ahora "
                    + situacion(cliente.getDeudaAcumulada());
        });
    }

    public OperacionMcp anularPago(String idPago) {
        UUID id = idPago(idPago);
        return new OperacionMcp(() -> {
            Pago pago = pagoRepositorio.findByIdPublico(id)
                    .orElseThrow(() -> new ResourceNotFoundException("No existe un pago con ese id. Buscalo con listar_pagos"));
            if (pago.getFechaAnulacion() != null) {
                throw new IllegalInputValues("Ese pago ya está anulado");
            }
            Usuario cliente = pago.getUsuario();
            BigDecimal deuda = deuda(cliente);
            return new Vista("Anular el pago de " + plata(pago.getMontoPagado()) + " de " + cliente.getNombreCompleto(),
                    List.of(identidad(cliente),
                            "Fecha del pago: " + pago.getFechaPago(),
                            "Hoy " + situacion(deuda),
                            "Después de anularlo " + situacion(deuda.add(pago.getMontoPagado())),
                            "El pago queda en la lista como anulado"),
                    List.of("La anulación no se puede deshacer. Si hiciera falta, se carga el pago de nuevo"));
        }, () -> {
            pagoService.anular(id);
            return "Pago anulado. El monto volvió a la deuda del cliente. Si era para corregirlo, falta cargar el pago correcto";
        });
    }

    public OperacionMcp clienteNuevo(String nombre, String dni, String email, String telefono) {
        String nombreLimpio = limpio(nombre);
        String dniLimpio = limpio(dni).replaceAll("[.\\s-]", "");
        String emailLimpio = limpio(email);
        String telefonoLimpio = limpio(telefono).replaceAll("[\\s()-]", "");
        if (nombreLimpio.length() < 3 || nombreLimpio.length() > 100) {
            throw new IllegalInputValues("Falta el nombre completo del cliente. Pediselo a la persona");
        }
        if (!dniLimpio.matches("\\d{7,15}")) {
            throw new IllegalInputValues("El DNI tiene que tener entre 7 y 15 números. Pediselo a la persona");
        }
        if (!emailLimpio.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalInputValues("El email no es válido. Pediselo a la persona");
        }
        if (!telefonoLimpio.isEmpty() && !telefonoLimpio.matches("\\+?\\d{10,15}")) {
            throw new IllegalInputValues("El teléfono tiene que tener entre 10 y 15 números, con código de área");
        }
        return new OperacionMcp(() -> {
            if (usuarioRepositorio.existsByDni(dniLimpio)) {
                throw new IllegalInputValues("Ya hay un cliente con el DNI " + dniLimpio + ". Buscalo con buscar_clientes");
            }
            if (usuarioRepositorio.existsByEmail(emailLimpio)) {
                throw new IllegalInputValues("Ya hay un cliente con el email " + emailLimpio + ". Buscalo con buscar_clientes");
            }
            List<String> avisos = usuarioRepositorio
                    .buscarParaMcp(nombreLimpio, false, null, PageRequest.of(0, 5)).getContent().stream()
                    .map(u -> "Ya existe alguien con un nombre igual o parecido: " + identidad(u))
                    .toList();
            return new Vista("Dar de alta a " + nombreLimpio,
                    List.of("DNI: " + dniLimpio, "Email: " + emailLimpio,
                            "Teléfono: " + (telefonoLimpio.isEmpty() ? "sin cargar" : telefonoLimpio),
                            "Se le manda un mail de bienvenida a esa dirección"),
                    avisos);
        }, () -> {
            UsuarioResponse cliente = usuarioService.crear(UsuarioRequest.builder()
                    .nombreCompleto(nombreLimpio).dni(dniLimpio).email(emailLimpio)
                    .telefono(telefonoLimpio.isEmpty() ? null : telefonoLimpio).rol(ROL.USER).build());
            return cliente.getNombreCompleto() + " quedó dado de alta. idCliente: " + cliente.getIdUsuario()
                    + ". Preguntá si quiere asignarle una o más bauleras";
        });
    }

    public OperacionMcp asignarBauleras(String idCliente, List<String> numeros) {
        List<String> pedidas = numeros(numeros);
        if (pedidas.isEmpty()) {
            throw new IllegalInputValues("Falta el número de la baulera");
        }
        return new OperacionMcp(() -> {
            Usuario cliente = consultas.buscarUsuario(idCliente);
            if (cliente.getEstado() == ESTADO_USUARIO.inactivo) {
                throw new IllegalInputValues(cliente.getNombreCompleto()
                        + " está dado de baja. Primero hay que darlo de alta de nuevo desde el panel web");
            }
            List<String> detalle = new ArrayList<>(List.of(identidad(cliente)));
            List<String> avisos = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (String numero : pedidas) {
                Baulera baulera = baulera(numero);
                Usuario ocupante = baulera.getUsuarioAsignado();
                if (baulera.getEstadoBaulera() == ESTADO_BAULERA.ocupada || ocupante != null) {
                    throw new IllegalInputValues("La baulera " + numero + " está ocupada"
                            + (ocupante == null ? "" : " por " + ocupante.getNombreCompleto()));
                }
                if (baulera.getEstadoBaulera() == ESTADO_BAULERA.mantenimiento) {
                    throw new IllegalInputValues("La baulera " + numero + " está en mantenimiento");
                }
                if (baulera.getEstadoBaulera() == ESTADO_BAULERA.reservada) {
                    avisos.add("La baulera " + numero + " está reservada. Preguntá si es para este cliente");
                }
                BigDecimal precio = precio(baulera);
                total = total.add(precio);
                detalle.add("Baulera " + numero + ": " + plata(precio) + " por mes");
            }
            detalle.add("Se suman " + plata(total) + " por mes a partir del próximo día 1. Hoy no cambia la deuda");
            detalle.add("Se le avisa por mail al cliente");
            return new Vista("Asignar " + bauleras(pedidas) + " a " + cliente.getNombreCompleto(), detalle, avisos);
        }, () -> {
            UsuarioResponse cliente = usuarioService.asignarBauleras(
                    consultas.buscarUsuario(idCliente).getIdPublico(),
                    pedidas.stream().map(n -> baulera(n).getIdPublico()).toList());
            return cliente.getNombreCompleto() + " ya tiene asignadas las bauleras: " + String.join(", ", pedidas)
                    + ". Si entra a mitad de mes y quieren cobrarle esos días, se puede hacer un remito con el monto que digan";
        });
    }

    public OperacionMcp liberarBaulera(String numero) {
        String nro = limpio(numero);
        return new OperacionMcp(() -> {
            Baulera baulera = baulera(nro);
            Usuario cliente = baulera.getUsuarioAsignado();
            if (cliente == null) {
                throw new IllegalInputValues("La baulera " + nro + " no está asignada a nadie");
            }
            return new Vista("Liberar la baulera " + nro + ", que tiene " + cliente.getNombreCompleto(),
                    List.of(identidad(cliente), "La baulera queda disponible para otro cliente",
                            "Se deja de cobrar a partir del próximo día 1. La deuda actual no cambia"),
                    avisoSiDebe(cliente));
        }, () -> {
            bauleraService.desasignarBaulera(baulera(nro).getIdPublico());
            return "La baulera " + nro + " quedó disponible";
        });
    }

    public OperacionMcp darDeBaja(String idCliente) {
        return new OperacionMcp(() -> {
            Usuario cliente = consultas.buscarUsuario(idCliente);
            if (cliente.getRol() != ROL.USER) {
                throw new IllegalInputValues(cliente.getNombreCompleto()
                        + " es un usuario del panel, no un cliente. Se maneja desde el panel web");
            }
            if (cliente.getEstado() == ESTADO_USUARIO.inactivo) {
                throw new IllegalInputValues(cliente.getNombreCompleto() + " ya está dado de baja");
            }
            List<String> numeros = cliente.getBauleras().stream().map(Baulera::getNroBaulera).toList();
            return new Vista("Dar de baja a " + cliente.getNombreCompleto(),
                    List.of(identidad(cliente),
                            numeros.isEmpty() ? "No tiene bauleras asignadas" : "Bauleras que se liberan: " + String.join(", ", numeros),
                            "Deja de sumar deuda. La deuda actual no cambia",
                            "No se borra: se puede dar de alta de nuevo desde el panel, pero las bauleras hay que asignarlas otra vez"),
                    avisoSiDebe(cliente));
        }, () -> usuarioService.darDeBaja(consultas.buscarUsuario(idCliente).getIdPublico()).getNombreCompleto()
                + " quedó dado de baja");
    }

    public OperacionMcp remito(String idCliente, String mes, BigDecimal montoMes, List<String> bauleras, BigDecimal deudaAnterior) {
        YearMonth periodo = mes(mes);
        if (montoMes == null || montoMes.signum() <= 0) {
            throw new IllegalInputValues("Falta el monto del mes. Preguntáselo a la persona");
        }
        List<String> pedidas = numeros(bauleras);
        return new OperacionMcp(() -> {
            Usuario cliente = consultas.buscarUsuario(idCliente);
            List<String> incluidas = baulerasDelRemito(cliente, pedidas);
            BigDecimal anterior = deudaAnterior == null ? deuda(cliente) : deudaAnterior;
            String nombreMes = RemitoService.nombrePeriodo(periodo);
            List<String> avisos = new ArrayList<>();
            if (remitoRepositorio.buscarParaMcp(cliente.getIdPublico(), nombreMes, PageRequest.of(0, 1)).getTotalElements() > 0) {
                avisos.add("Este cliente ya tiene un remito de " + nombreMes + ". Preguntá si quiere hacer otro");
            }
            pedidas.forEach(numero -> avisoBauleraAjena(cliente, baulera(numero)).ifPresent(avisos::add));
            return new Vista("Crear el remito de " + nombreMes + " de " + cliente.getNombreCompleto(),
                    List.of(identidad(cliente),
                            "Incluye " + bauleras(incluidas),
                            "Importe del mes: " + plata(montoMes),
                            (anterior.signum() < 0 ? "Saldo a favor: " : "Deuda anterior: ") + plata(anterior.abs()),
                            "Total del remito: " + plata(montoMes.add(anterior).max(BigDecimal.ZERO)),
                            "El remito es un comprobante: no cambia la deuda ni se manda por mail"),
                    avisos);
        }, () -> {
            Usuario cliente = consultas.buscarUsuario(idCliente);
            remitoService.crearRemitoManual(RemitoManualRequest.builder()
                    .idUsuario(cliente.getIdPublico()).periodo(periodo.toString())
                    .bauleras(baulerasDelRemito(cliente, pedidas)).montoMes(montoMes)
                    .deudaAnterior(deudaAnterior == null ? deuda(cliente) : deudaAnterior)
                    .guardar(true).build());
            return "Remito creado. El PDF se descarga desde Remitos, en el panel web";
        });
    }

    private List<String> baulerasDelRemito(Usuario cliente, List<String> pedidas) {
        if (!pedidas.isEmpty()) {
            pedidas.forEach(this::baulera);
            return pedidas;
        }
        List<String> propias = cliente.getBauleras().stream().map(Baulera::getNroBaulera).toList();
        if (propias.isEmpty()) {
            throw new IllegalInputValues(cliente.getNombreCompleto() + " no tiene bauleras. Preguntá cuáles van en el remito");
        }
        return propias;
    }

    /** Un remito puede llevar bauleras que no son del cliente, pero la persona tiene que saberlo antes de confirmar. */
    private static Optional<String> avisoBauleraAjena(Usuario cliente, Baulera baulera) {
        Usuario dueno = baulera.getUsuarioAsignado();
        if (dueno != null && Objects.equals(dueno.getIdPublico(), cliente.getIdPublico())) {
            return Optional.empty();
        }
        return Optional.of("La baulera " + baulera.getNroBaulera() + " no es de " + cliente.getNombreCompleto() + ": "
                + (dueno == null ? "no la tiene nadie" : "es de " + dueno.getNombreCompleto())
                + ". Preguntá si va igual en el remito");
    }

    private Baulera baulera(String numero) {
        return bauleraRepositorio.findByNroBaulera(numero)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la baulera " + numero));
    }

    private static int montoEntero(BigDecimal monto) {
        if (monto == null || monto.signum() <= 0) {
            throw new IllegalInputValues("El monto del pago tiene que ser mayor a 0");
        }
        try {
            return monto.intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalInputValues("El monto tiene que ser en pesos enteros, sin centavos, y menor a 2.000 millones");
        }
    }

    private static UUID idPago(String id) {
        try {
            return UUID.fromString(limpio(id));
        } catch (IllegalArgumentException e) {
            throw new IllegalInputValues("idPago no es válido. Usá el idPago que devuelve listar_pagos");
        }
    }

    private static YearMonth mes(String mes) {
        try {
            return YearMonth.parse(limpio(mes));
        } catch (DateTimeParseException e) {
            throw new IllegalInputValues("El mes '" + limpio(mes) + "' no es válido. Formato: yyyy-MM");
        }
    }

    private static List<String> numeros(List<String> numeros) {
        return numeros == null ? List.of() : numeros.stream()
                .filter(Objects::nonNull).map(String::trim).filter(n -> !n.isEmpty()).distinct().toList();
    }

    private static List<String> avisoSiDebe(Usuario cliente) {
        BigDecimal deuda = deuda(cliente);
        return deuda.signum() > 0
                ? List.of(cliente.getNombreCompleto() + " todavía debe " + plata(deuda))
                : List.of();
    }

    // Nombre, mail y bauleras: lo que se usa para distinguir a dos clientes con el mismo nombre
    private static String identidad(Usuario u) {
        List<String> numeros = u.getBauleras().stream().map(Baulera::getNroBaulera).toList();
        return u.getNombreCompleto() + " (" + u.getEmail() + ", "
                + (numeros.isEmpty() ? "sin bauleras" : bauleras(numeros)) + ")";
    }

    private static String bauleras(List<String> numeros) {
        return (numeros.size() == 1 ? "la baulera " : "las bauleras ") + String.join(", ", numeros);
    }

    private static String situacion(BigDecimal deuda) {
        BigDecimal valor = deuda == null ? BigDecimal.ZERO : deuda;
        return switch (valor.signum()) {
            case 1 -> "debe " + plata(valor);
            case -1 -> "tiene " + plata(valor.negate()) + " a favor";
            default -> "está al día";
        };
    }

    private static BigDecimal deuda(Usuario u) {
        return u.getDeudaAcumulada() == null ? BigDecimal.ZERO : u.getDeudaAcumulada();
    }

    private static BigDecimal precio(Baulera b) {
        return b.getTipoBaulera() == null || b.getTipoBaulera().getPrecioMensual() == null
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(b.getTipoBaulera().getPrecioMensual());
    }

    static String plata(BigDecimal monto) {
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR"));
        int decimales = monto.stripTrailingZeros().scale() <= 0 ? 0 : 2;
        formato.setMinimumFractionDigits(decimales);
        formato.setMaximumFractionDigits(decimales);
        return "$ " + formato.format(monto);
    }

    private static String limpio(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
