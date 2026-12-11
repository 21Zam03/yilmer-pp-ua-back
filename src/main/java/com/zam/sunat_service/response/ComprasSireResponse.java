package com.zam.sunat_service.response;

public record ComprasSireResponse(
        String ruc,
        String periodo,
        // Último ticket de compras del periodo (en cualquier estado); null si nunca se sincronizó.
        TicketSireResponse ultimaSincronizacion,
        ComprasSireResumenResponse resumen,
        PageResponse<CompraSireResponse> compras
) {
}
