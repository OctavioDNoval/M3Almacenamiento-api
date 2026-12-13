package com.example.m3almacenamiento.mcp;

import com.example.m3almacenamiento.modelo.DTO.mcp.OperacionMcp;
import com.example.m3almacenamiento.modelo.DTO.mcp.ResultadoMcp;
import com.example.m3almacenamiento.modelo.DTO.mcp.VistaPreviaMcp;
import com.example.m3almacenamiento.servicios.ConfirmacionMcpService;
import com.example.m3almacenamiento.servicios.OperacionMcpService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;

/**
 * Cambios que se pueden pedir desde Claude. Las preparar_* no guardan nada: devuelven una vista previa
 * con un código, y solo confirmar_operacion ejecuta.
 */
@Component
@RequiredArgsConstructor
public class HerramientasOperacionMcp {
    private static final String NO_GUARDA = " No guarda nada: devuelve una vista previa para mostrarle a la persona.";
    private static final String ID_CLIENTE = "idCliente que devuelve buscar_clientes";

    private final OperacionMcpService operaciones;
    private final ConfirmacionMcpService confirmaciones;

    @McpTool(name = "preparar_pago", title = "Preparar un pago",
            description = "Prepara el registro de un pago, que baja la deuda del cliente. Usala cuando pidan bajar, descontar o saldar deuda, "
                    + "o digan que alguien pagó. Acepta pagos parciales y adelantados." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararPago(
            @McpToolParam(description = ID_CLIENTE) String idCliente,
            @McpToolParam(description = "Monto pagado en pesos enteros, sin centavos. Por ejemplo 45000") BigDecimal monto) {
        return preparar(() -> operaciones.pago(idCliente, monto));
    }

    @McpTool(name = "preparar_anulacion_pago", title = "Preparar la anulación de un pago",
            description = "Prepara la anulación de un pago mal cargado: el monto vuelve a la deuda y el pago queda marcado como anulado. "
                    + "Para corregir un monto, anulá el pago y después cargá el correcto." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararAnulacionPago(
            @McpToolParam(description = "idPago que devuelve listar_pagos") String idPago) {
        return preparar(() -> operaciones.anularPago(idPago));
    }

    @McpTool(name = "preparar_cliente_nuevo", title = "Preparar el alta de un cliente",
            description = "Prepara el alta de un cliente. Pedile a la persona los datos que falten, nunca los inventes. "
                    + "Después del alta, preguntá si quiere asignarle bauleras." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararClienteNuevo(
            @McpToolParam(description = "Nombre y apellido") String nombre,
            @McpToolParam(description = "DNI, solo números") String dni,
            @McpToolParam(description = "Email del cliente. Ahí recibe los avisos de deuda") String email,
            @McpToolParam(required = false, description = "Teléfono con código de área") String telefono) {
        return preparar(() -> operaciones.clienteNuevo(nombre, dni, email, telefono));
    }

    @McpTool(name = "preparar_asignacion_bauleras", title = "Preparar la asignación de bauleras",
            description = "Prepara la asignación de una o más bauleras libres a un cliente." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararAsignacionBauleras(
            @McpToolParam(description = ID_CLIENTE) String idCliente,
            @McpToolParam(description = "Números de las bauleras, por ejemplo [\"14\", \"15\"]") List<String> numeros) {
        return preparar(() -> operaciones.asignarBauleras(idCliente, numeros));
    }

    @McpTool(name = "preparar_liberacion_baulera", title = "Preparar la liberación de una baulera",
            description = "Prepara la liberación de una baulera ocupada, que queda disponible. El cliente sigue activo." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararLiberacionBaulera(
            @McpToolParam(description = "Número de la baulera, por ejemplo 14") String numero) {
        return preparar(() -> operaciones.liberarBaulera(numero));
    }

    @McpTool(name = "preparar_baja_cliente", title = "Preparar la baja de un cliente",
            description = "Prepara la baja de un cliente que se va: queda inactivo y se liberan todas sus bauleras. "
                    + "No lo borra. Borrar clientes solo se puede desde el panel web." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararBajaCliente(
            @McpToolParam(description = ID_CLIENTE) String idCliente) {
        return preparar(() -> operaciones.darDeBaja(idCliente));
    }

    @McpTool(name = "preparar_remito", title = "Preparar un remito",
            description = "Prepara un remito manual, por ejemplo para cobrar parte de un mes a alguien que entró a mitad de mes. "
                    + "Preguntá siempre el monto: no calcules la proporción por tu cuenta. Si el cliente no tiene bauleras, preguntá cuáles van "
                    + "en la misma pregunta. El remito no cambia la deuda." + NO_GUARDA,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public VistaPreviaMcp prepararRemito(
            @McpToolParam(description = ID_CLIENTE) String idCliente,
            @McpToolParam(description = "Mes del remito, yyyy-MM. Si no lo dicen, el mes actual") String mes,
            @McpToolParam(description = "Importe del mes en pesos, sin la deuda anterior") BigDecimal montoMes,
            @McpToolParam(required = false, description = "Números de las bauleras. Si se omite, todas las del cliente") List<String> bauleras,
            @McpToolParam(required = false, description = "Deuda anterior a incluir. Si se omite, la deuda actual del cliente. 0 para no incluirla") BigDecimal deudaAnterior) {
        return preparar(() -> operaciones.remito(idCliente, mes, montoMes, bauleras, deudaAnterior));
    }

    @McpTool(name = "confirmar_operacion", title = "Confirmar y guardar el cambio",
            description = "Ejecuta de verdad una operación preparada. Llamala solo después de mostrar la vista previa con sus avisos "
                    + "y de que la persona haya respondido que sí en un mensaje posterior. El pedido original no cuenta como confirmación. "
                    + "Repetir el mismo código no duplica el cambio.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = true, openWorldHint = false))
    public ResultadoMcp confirmarOperacion(
            @McpToolParam(description = "codigo que devolvió la vista previa") String codigo) {
        return Respuesta.ejecutar("El sistema falló al guardar. Antes de repetir el pedido, fijate con una consulta si el cambio quedó hecho",
                () -> confirmaciones.confirmar(codigo));
    }

    private VistaPreviaMcp preparar(Supplier<OperacionMcp> operacion) {
        return Respuesta.ejecutar("El sistema no pudo preparar el cambio y no se guardó nada. Probá de nuevo en un rato",
                () -> confirmaciones.preparar(operacion.get()));
    }
}
