package com.zam.sunat_service.response;

import java.math.BigDecimal;

/**
 * Totales de compras de todo el periodo (no solo de la página ni del filtro de búsqueda).
 */
public record ComprasSireResumenResponse(
        long cantidad,
        BigDecimal baseImponible,
        BigDecimal igv,
        BigDecimal valorNoGravado,
        BigDecimal total
) {

    // SUM devuelve null cuando el periodo no tiene compras.
    public ComprasSireResumenResponse {
        baseImponible = baseImponible != null ? baseImponible : BigDecimal.ZERO;
        igv = igv != null ? igv : BigDecimal.ZERO;
        valorNoGravado = valorNoGravado != null ? valorNoGravado : BigDecimal.ZERO;
        total = total != null ? total : BigDecimal.ZERO;
    }

}
