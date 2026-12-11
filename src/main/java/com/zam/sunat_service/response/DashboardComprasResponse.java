package com.zam.sunat_service.response;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Compras de un periodo para el dashboard, en soles (las de otra moneda se convierten con su tipo de cambio).
 */
public record DashboardComprasResponse(
        long cantidad,
        // IGV de compras que da crédito fiscal (destinos DG y DGNG).
        BigDecimal igvCredito,
        BigDecimal total,
        // Costo de las compras sin el IGV recuperable: total - igvCredito. El IGV sin crédito (DNG) queda como costo.
        BigDecimal costoSinIgv
) {

    // Usado por la consulta JPQL (CompraSireRepository.resumenPeriodo).
    public DashboardComprasResponse(long cantidad, BigDecimal igvCredito, BigDecimal total) {
        this(cantidad, soles(igvCredito), soles(total), soles(total).subtract(soles(igvCredito)));
    }

    // SUM devuelve null sin compras; la conversión deja más de 2 decimales.
    private static BigDecimal soles(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO.setScale(2) : valor.setScale(2, RoundingMode.HALF_UP);
    }

}
