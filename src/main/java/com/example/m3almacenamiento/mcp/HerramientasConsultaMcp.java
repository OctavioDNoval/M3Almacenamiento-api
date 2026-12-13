package com.example.m3almacenamiento.mcp;

import com.example.m3almacenamiento.excepciones.IllegalInputValues;
import com.example.m3almacenamiento.excepciones.ResourceNotFoundException;
import com.example.m3almacenamiento.modelo.DTO.mcp.*;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_BAULERA;
import com.example.m3almacenamiento.modelo.enumerados.ESTADO_USUARIO;
import com.example.m3almacenamiento.servicios.ConsultaMcpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Herramientas de consulta que ve Claude. Las descripciones son parte del comportamiento:
 * es lo que Claude lee para decidir cuál usar y cómo.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class HerramientasConsultaMcp {
    private static final String PAGINA = "Número de página, desde 1. Si se omite, la primera";

    private final ConsultaMcpService consultas;

    @McpTool(name = "buscar_clientes", title = "Buscar clientes",
            description = "Busca clientes por nombre, email, DNI o teléfono y devuelve su idCliente, deuda y bauleras. "
                    + "Es el primer paso para cualquier consulta sobre una persona. "
                    + "Con soloConDeuda=true devuelve los que deben, de mayor a menor deuda. Sin texto, lista todos. "
                    + "Deuda negativa = saldo a favor. El rol USER es un cliente común; ADMIN y SEMIADMIN son usuarios del panel.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public PaginaMcp<ClienteMcp> buscarClientes(
            @McpToolParam(required = false, description = "Parte del nombre, email, DNI o teléfono") String texto,
            @McpToolParam(required = false, description = "true para traer solo los que deben plata") Boolean soloConDeuda,
            @McpToolParam(required = false, description = "Filtrar por estado del cliente") ESTADO_USUARIO estado,
            @McpToolParam(required = false, description = PAGINA) Integer pagina) {
        return ejecutar(() -> consultas.buscarClientes(texto, soloConDeuda, estado, pagina));
    }

    @McpTool(name = "ver_cliente", title = "Ver ficha de cliente",
            description = "Ficha completa de un cliente: datos, deuda, bauleras con su precio, cuánto se le cobra por mes "
                    + "y sus últimos 5 pagos y remitos.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public ClienteDetalleMcp verCliente(
            @McpToolParam(description = "idCliente que devuelve buscar_clientes") String idCliente) {
        return ejecutar(() -> consultas.verCliente(idCliente));
    }

    @McpTool(name = "buscar_bauleras", title = "Buscar bauleras",
            description = "Busca bauleras por número exacto, tipo o estado, y dice quién la ocupa. "
                    + "Para las que se pueden alquilar usá estado=disponible. Ordenadas por número.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public PaginaMcp<BauleraMcp> buscarBauleras(
            @McpToolParam(required = false, description = "Número exacto de la baulera, por ejemplo 14") String numero,
            @McpToolParam(required = false, description = "Nombre del tipo, o una parte") String tipo,
            @McpToolParam(required = false, description = "Filtrar por estado") ESTADO_BAULERA estado,
            @McpToolParam(required = false, description = PAGINA) Integer pagina) {
        return ejecutar(() -> consultas.buscarBauleras(numero, tipo, estado, pagina));
    }

    @McpTool(name = "listar_tipos_baulera", title = "Tipos y precios",
            description = "Tipos de baulera con su precio mensual, cuántas hay y cuántas están disponibles. "
                    + "Sirve para responder precios y qué hay para ofrecer.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public List<TipoBauleraMcp> listarTiposBaulera() {
        return ejecutar(consultas::listarTipos);
    }

    @McpTool(name = "listar_pagos", title = "Listar pagos",
            description = "Pagos recibidos, del más nuevo al más viejo, filtrando por cliente y/o fechas. "
                    + "montoTotal es la suma de todos los pagos del filtro, no solo los de esta página. "
                    + "Usala para saber cuánto se cobró en un período.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public PagosMcp listarPagos(
            @McpToolParam(required = false, description = "idCliente que devuelve buscar_clientes. Si se omite, todos") String idCliente,
            @McpToolParam(required = false, description = "Desde esta fecha inclusive, yyyy-MM-dd") String desde,
            @McpToolParam(required = false, description = "Hasta esta fecha inclusive, yyyy-MM-dd") String hasta,
            @McpToolParam(required = false, description = PAGINA) Integer pagina) {
        return ejecutar(() -> consultas.listarPagos(idCliente, desde, hasta, pagina));
    }

    @McpTool(name = "listar_remitos", title = "Listar remitos",
            description = "Remitos emitidos, del más nuevo al más viejo, filtrando por cliente y/o mes. "
                    + "total = importePeriodo + deudaAnterior, con mínimo 0. Un remito no indica si fue pagado. "
                    + "El PDF se descarga desde el panel web.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public PaginaMcp<RemitoMcp> listarRemitos(
            @McpToolParam(required = false, description = "idCliente que devuelve buscar_clientes. Si se omite, todos") String idCliente,
            @McpToolParam(required = false, description = "Mes del remito, yyyy-MM") String mes,
            @McpToolParam(required = false, description = PAGINA) Integer pagina) {
        return ejecutar(() -> consultas.listarRemitos(idCliente, mes, pagina));
    }

    @McpTool(name = "resumen_general", title = "Resumen del negocio",
            description = "Números generales: clientes activos y con deuda, deuda total, cobrado en el mes en curso, "
                    + "ocupación y facturación mensual (suma de los precios de las bauleras ocupadas). "
                    + "Para saber quiénes deben, usá buscar_clientes con soloConDeuda=true.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public ResumenMcp resumenGeneral() {
        return ejecutar(consultas::resumen);
    }

    // Spring AI le manda a Claude el mensaje de la excepción: solo dejamos pasar los que escribimos nosotros
    private <T> T ejecutar(Supplier<T> consulta) {
        try {
            return consulta.get();
        } catch (IllegalInputValues | ResourceNotFoundException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Error en una consulta del conector de Claude", e);
            throw new IllegalStateException("El sistema no pudo completar la consulta. Probá de nuevo en un rato");
        }
    }
}
