package com.zam.sunat_service.response;

import com.zam.sunat_service.entity.CompraSireEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CompraSireResponse(
        Long compraId,
        String rucContribuyente,
        String razonSocialContribuyente,
        String periodo,
        String car,
        LocalDate fechaEmision,
        LocalDate fechaVencimiento,
        String tipoComprobante,
        String serie,
        String numero,
        String tipoDocProveedor,
        String numDocProveedor,
        String razonSocialProveedor,
        BigDecimal baseGravadaDG,
        BigDecimal igvDG,
        BigDecimal baseGravadaDGNG,
        BigDecimal igvDGNG,
        BigDecimal baseGravadaDNG,
        BigDecimal igvDNG,
        BigDecimal valorNoGravado,
        BigDecimal isc,
        BigDecimal icbper,
        BigDecimal otrosTributos,
        BigDecimal total,
        String moneda,
        BigDecimal tipoCambio,
        LocalDate fechaEmisionModificado,
        String tipoComprobanteModificado,
        String serieModificado,
        String numeroModificado
) {

    public static CompraSireResponse from(CompraSireEntity c) {
        return new CompraSireResponse(
                c.getCompraId(),
                c.getRucContribuyente(),
                c.getRazonSocialContribuyente(),
                c.getPeriodo(),
                c.getCar(),
                c.getFechaEmision(),
                c.getFechaVencimiento(),
                c.getTipoComprobante(),
                c.getSerie(),
                c.getNumero(),
                c.getTipoDocProveedor(),
                c.getNumDocProveedor(),
                c.getRazonSocialProveedor(),
                c.getBaseGravadaDG(),
                c.getIgvDG(),
                c.getBaseGravadaDGNG(),
                c.getIgvDGNG(),
                c.getBaseGravadaDNG(),
                c.getIgvDNG(),
                c.getValorNoGravado(),
                c.getIsc(),
                c.getIcbper(),
                c.getOtrosTributos(),
                c.getTotal(),
                c.getMoneda(),
                c.getTipoCambio(),
                c.getFechaEmisionModificado(),
                c.getTipoComprobanteModificado(),
                c.getSerieModificado(),
                c.getNumeroModificado()
        );
    }

}
