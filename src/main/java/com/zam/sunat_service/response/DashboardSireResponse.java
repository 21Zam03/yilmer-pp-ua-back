package com.zam.sunat_service.response;

import com.zam.sunat_service.entity.ProgramacionSireEntity;
import com.zam.sunat_service.entity.TicketSireEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record DashboardSireResponse(
        // Periodo consultado (yyyyMM); por defecto el mes anterior, el que normalmente se declara.
        String periodo,
        // Cliente filtrado; null = todos los clientes.
        String ruc,
        String razonSocial,
        VentasSireResumenResponse ventasPeriodo,
        long clientesConVentas,
        DashboardComprasResponse comprasPeriodo,
        LiquidacionIgv liquidacion,
        Cobertura cobertura,
        // Vacío cuando se filtra por un cliente.
        List<DashboardTopClienteResponse> topClientes,
        // 12 meses hasta el periodo consultado, del más antiguo al más reciente; los meses sin datos vienen en cero.
        List<DashboardTendenciaResponse> tendencia,
        Sincronizaciones sincronizaciones,
        Programaciones programaciones
) {

    /**
     * Liquidación del IGV del periodo (como el PDT 621, sin prorrata ni saldos de meses anteriores) y ganancia
     * aproximada con lo registrado en el SIRE. Montos en soles.
     */
    public record LiquidacionIgv(
            // Débito fiscal: IGV de las ventas.
            BigDecimal igvVentas,
            // Crédito fiscal: IGV de compras con destino DG y DGNG.
            BigDecimal igvCompras,
            // igvVentas - igvCompras. Negativo = saldo a favor del contribuyente.
            BigDecimal igvPorPagar,
            // Ventas sin IGV: importe total - IGV.
            BigDecimal ventasSinIgv,
            // Compras sin el IGV recuperable: total - crédito fiscal.
            BigDecimal comprasSinIgv,
            // ventasSinIgv - comprasSinIgv. No incluye planilla, gastos sin comprobante ni impuesto a la renta.
            BigDecimal gananciaNeta
    ) {
    }

    /**
     * Cuántos clientes tienen sincronizado cada libro en el periodo. Si hay menos con compras que con ventas, el IGV
     * por pagar y la ganancia salen inflados (faltan compras por descontar).
     */
    public record Cobertura(
            long clientesVentasSincronizadas,
            long clientesComprasSincronizadas
    ) {
    }

    /**
     * Tickets creados en los últimos {@code dias} días, por estado. erroresVigentes son los tickets en ERROR que
     * siguen siendo la última sincronización de su cliente y periodo (si después se sincronizó bien, ya no cuentan).
     */
    public record Sincronizaciones(
            int dias,
            long enCurso,
            long completados,
            long vacios,
            long errores,
            long totalErroresVigentes,
            List<ErrorSincronizacion> erroresVigentes
    ) {
    }

    public record ErrorSincronizacion(
            Long ticketId,
            String ruc,
            String razonSocial,
            String periodo,
            String mensaje,
            LocalDateTime fecha
    ) {

        public static ErrorSincronizacion from(TicketSireEntity t) {
            return new ErrorSincronizacion(t.getTicketId(), t.getClient().getRuc(), t.getClient().getBusinessName(),
                    t.getPeriodo(), t.getMensaje(), t.getFechaActualizacion());
        }

    }

    public record Programaciones(
            long activas,
            long pausadas,
            List<ProgramacionItem> proximas,
            List<ProgramacionItem> pausadasLista
    ) {
    }

    public record ProgramacionItem(
            String ruc,
            String razonSocial,
            int intervaloHoras,
            LocalDateTime proximaEjecucion,
            LocalDateTime ultimaEjecucion,
            String ultimoError
    ) {

        public static ProgramacionItem from(ProgramacionSireEntity p) {
            return new ProgramacionItem(p.getClient().getRuc(), p.getClient().getBusinessName(), p.getIntervaloHoras(),
                    p.isActivo() ? p.getProximaEjecucion() : null, p.getUltimaEjecucion(), p.getUltimoError());
        }

    }

}
