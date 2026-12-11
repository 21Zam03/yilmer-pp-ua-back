package com.zam.sunat_service.service;

import com.zam.sunat_service.response.DashboardClientesResponse;
import com.zam.sunat_service.response.DashboardSireResponse;

public interface DashboardService {

    DashboardClientesResponse obtenerResumenClientes();

    /**
     * Ventas, compras y liquidación del IGV del periodo (por defecto el mes anterior), de todos los clientes o de uno
     * (ruc), con la tendencia de 12 meses hasta ese periodo. Las sincronizaciones y programaciones son siempre globales.
     */
    DashboardSireResponse obtenerResumenSire(String periodo, String ruc);

}
