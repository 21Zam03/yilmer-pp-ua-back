package com.zam.sunat_service.response;

import java.math.BigDecimal;

/** Ventas (y compras, en soles) de un periodo sumando todos los clientes que lo tienen sincronizado, o uno solo. */
public record DashboardTendenciaResponse(
        String periodo,
        long cantidad,
        BigDecimal importeTotal,
        // Cuántos clientes aportan a este periodo: un mes con menos clientes sincronizados no es comparable.
        long clientes,
        BigDecimal comprasTotal
) {

    public DashboardTendenciaResponse {
        importeTotal = importeTotal != null ? importeTotal : BigDecimal.ZERO;
        comprasTotal = comprasTotal != null ? comprasTotal : BigDecimal.ZERO;
    }

    // Usado por la consulta JPQL de ventas (VentaSireRepository.tendencia); las compras se agregan con withCompras.
    public DashboardTendenciaResponse(String periodo, long cantidad, BigDecimal importeTotal, long clientes) {
        this(periodo, cantidad, importeTotal, clientes, BigDecimal.ZERO);
    }

    public DashboardTendenciaResponse withCompras(BigDecimal compras) {
        return new DashboardTendenciaResponse(periodo, cantidad, importeTotal, clientes, compras);
    }

}
