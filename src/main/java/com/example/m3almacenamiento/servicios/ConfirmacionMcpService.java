package com.example.m3almacenamiento.servicios;

import com.example.m3almacenamiento.configuracion.audit.MarcaClaude;
import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp;
import com.example.m3almacenamiento.modelo.DTO.mcp.ResultadoMcp;
import com.example.m3almacenamiento.modelo.DTO.mcp.VistaPreviaMcp;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * Ningún cambio pedido desde Claude se ejecuta sin una vista previa antes.
 * Las operaciones pendientes viven en memoria: si la API reinicia, se preparan de nuevo.
 * Los métodos son synchronized para que dos confirmaciones a la vez no se pisen.
 */
@Service
public class ConfirmacionMcpService {
    static final Duration VIGENCIA = Duration.ofMinutes(15);
    private static final String SIGUIENTE_PASO = "Todavía no se hizo ningún cambio. Mostrale a la persona el resumen, "
            + "el detalle y todos los avisos, y esperá que responda que sí. Recién ahí llamá a confirmar_operacion con este código.";

    private final MarcaClaude marcaClaude;
    private final TransactionTemplate soloLectura;
    private final Map<String, Pendiente> pendientes = new HashMap<>();
    private final SecureRandom azar = new SecureRandom();
    private Clock reloj = Clock.systemUTC();

    public ConfirmacionMcpService(MarcaClaude marcaClaude, PlatformTransactionManager transacciones) {
        this.marcaClaude = marcaClaude;
        this.soloLectura = new TransactionTemplate(transacciones);
        this.soloLectura.setReadOnly(true);
    }

    void setReloj(Clock reloj) {
        this.reloj = reloj;
    }

    public synchronized VistaPreviaMcp preparar(OperacionMcp operacion) {
        Instant ahora = reloj.instant();
        pendientes.values().removeIf(p -> p.vence.isBefore(ahora));

        OperacionMcp.Vista vista = soloLectura.execute(estado -> operacion.vista().get());
        byte[] bytes = new byte[6];
        azar.nextBytes(bytes);
        String codigo = HexFormat.of().formatHex(bytes);
        pendientes.put(codigo, new Pendiente(quien(), operacion, vista, ahora.plus(VIGENCIA)));
        return new VistaPreviaMcp(codigo, vista.resumen(), vista.detalle(), vista.avisos(), SIGUIENTE_PASO);
    }

    public synchronized ResultadoMcp confirmar(String codigo) {
        Pendiente pendiente = codigo == null ? null : pendientes.get(codigo.trim());
        if (pendiente == null || !pendiente.email.equals(quien()) || pendiente.vence.isBefore(reloj.instant())) {
            throw new IllegalInputValues("El código no existe o venció. Si no sabés si el cambio llegó a hacerse, "
                    + "fijate con una consulta. Para hacerlo, prepará la operación de nuevo y mostrá la vista previa");
        }
        // Reintento de algo ya hecho (por ejemplo, si se cortó la respuesta): no se repite
        if (pendiente.resultado != null) {
            return new ResultadoMcp("Ya estaba hecho, no se repitió. " + pendiente.resultado);
        }

        pendiente.resultado = marcaClaude.ejecutar(() -> {
            if (!pendiente.operacion.vista().get().equals(pendiente.vista)) {
                throw new IllegalInputValues("Los datos cambiaron desde la vista previa y no se hizo ningún cambio. "
                        + "Prepará la operación de nuevo y mostrá la nueva vista previa");
            }
            return pendiente.operacion.ejecucion().get();
        });
        return new ResultadoMcp(pendiente.resultado);
    }

    private static String quien() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    private static final class Pendiente {
        private final String email;
        private final OperacionMcp operacion;
        private final OperacionMcp.Vista vista;
        private final Instant vence;
        private String resultado;

        private Pendiente(String email, OperacionMcp operacion, OperacionMcp.Vista vista, Instant vence) {
            this.email = email;
            this.operacion = operacion;
            this.vista = vista;
            this.vence = vence;
        }
    }
}
