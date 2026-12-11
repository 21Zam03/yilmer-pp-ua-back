package com.zam.sunat_service.integration;

import com.zam.sunat_service.entity.ClientEntity;
import com.zam.sunat_service.entity.CompraSireEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.zam.sunat_service.integration.SireArchivoTxt.*;

/**
 * Convierte el ZIP de la propuesta RCE (Registro de Compras Electrónico) en entidades CompraSireEntity.
 * La lectura del ZIP es común con ventas (ver SireArchivoTxt).
 * <p>
 * TXT separado por "|", primera línea = cabecera, 80 columnas. A diferencia de ventas, las columnas 11-13
 * son el PROVEEDOR; 0-1 son el contribuyente (comprador). Las columnas se leen por posición porque la
 * cabecera del RCE repite nombres ("Apellidos y Nombres o Razón social").
 */
@Slf4j
@Component
public class SireComprasTxtParser {

    private static final int RUC = 0;
    private static final int RAZON_SOCIAL = 1;
    private static final int PERIODO = 2;
    private static final int CAR = 3;
    private static final int FECHA_EMISION = 4;
    private static final int FECHA_VENCIMIENTO = 5;
    private static final int TIPO_CP = 6;
    private static final int SERIE = 7;
    private static final int ANIO_DUA = 8;
    private static final int NUMERO = 9;
    private static final int NUMERO_FINAL = 10;
    private static final int PROVEEDOR_TIPO_DOC = 11;
    private static final int PROVEEDOR_NRO_DOC = 12;
    private static final int PROVEEDOR_NOMBRE = 13;
    private static final int BI_DG = 14;
    private static final int IGV_DG = 15;
    private static final int BI_DGNG = 16;
    private static final int IGV_DGNG = 17;
    private static final int BI_DNG = 18;
    private static final int IGV_DNG = 19;
    private static final int VALOR_NG = 20;
    private static final int ISC = 21;
    private static final int ICBPER = 22;
    private static final int OTROS_TRIBUTOS = 23;
    private static final int TOTAL = 24;
    private static final int MONEDA = 25;
    private static final int TIPO_CAMBIO = 26;
    private static final int MOD_FECHA_EMISION = 27;
    private static final int MOD_TIPO_CP = 28;
    private static final int MOD_SERIE = 29;
    private static final int MOD_COD_DAM_DSI = 30;
    private static final int MOD_NUMERO = 31;
    // 32 Clasif. Bss y Sss | 33 ID Proyecto Operadores | 34 PorcPart: no se usan.
    private static final int IMB = 35;
    private static final int CAR_ORIGINAL = 36;
    private static final int DETRACCION = 37;
    private static final int TIPO_NOTA = 38;
    private static final int ESTADO_COMPROBANTE = 39;
    private static final int INCAL = 40;
    // Desde la 41 vienen CLU1..CLU39 (campos libres), que no se guardan.

    // Mínimo de columnas para considerar válida una línea (hasta Total CP inclusive).
    private static final int COLUMNAS_MINIMAS = TOTAL + 1;

    public List<CompraSireEntity> parsear(byte[] archivo, ClientEntity client, String periodo) {
        return parsearLineas(leerLineas(archivo, client.getRuc(), periodo), client, periodo);
    }

    /**
     * Mapea las líneas del TXT (la primera es la cabecera y se ignora). Las líneas sin CAR o con menos
     * columnas de las esperadas se descartan; si SUNAT repitiera un CAR, se queda la última aparición.
     */
    public List<CompraSireEntity> parsearLineas(List<String> lineas, ClientEntity client, String periodo) {
        String ruc = client != null ? client.getRuc() : null;
        Map<String, CompraSireEntity> compras = new LinkedHashMap<>();
        int descartadas = 0;
        for (int i = 1; i < lineas.size(); i++) {
            String linea = lineas.get(i);
            if (linea.isBlank()) {
                continue;
            }
            String[] campos = linea.split("\\|", -1);
            String car = texto(campos, CAR);
            if (campos.length < COLUMNAS_MINIMAS || car == null) {
                descartadas++;
                log.warn("SIRE compras {} {}: línea {} descartada (columnas={}, CAR={})", ruc, periodo, i + 1, campos.length, car);
                continue;
            }
            compras.put(car, mapear(campos, client, periodo, i + 1));
        }
        if (descartadas > 0) {
            log.warn("SIRE compras {} {}: {} líneas descartadas de {}", ruc, periodo, descartadas, lineas.size() - 1);
        }
        return new ArrayList<>(compras.values());
    }

    /**
     * Mapea una línea de datos del TXT del RCE. numeroLinea solo se usa en los mensajes de error.
     */
    public CompraSireEntity mapear(String[] c, ClientEntity client, String periodo, int numeroLinea) {
        CompraSireEntity compra = new CompraSireEntity();
        compra.setClient(client);
        String periodoTxt = texto(c, PERIODO);
        compra.setPeriodo(periodo != null ? periodo : recortar(periodoTxt, 6));

        compra.setRucContribuyente(recortar(texto(c, RUC), 11));
        compra.setRazonSocialContribuyente(recortar(texto(c, RAZON_SOCIAL), 255));

        compra.setCar(recortar(texto(c, CAR), 40));
        compra.setFechaEmision(fecha(texto(c, FECHA_EMISION), numeroLinea));
        compra.setFechaVencimiento(fecha(texto(c, FECHA_VENCIMIENTO), numeroLinea));
        compra.setTipoComprobante(recortar(texto(c, TIPO_CP), 4));
        compra.setSerie(recortar(texto(c, SERIE), 20));
        compra.setAnioDua(recortar(texto(c, ANIO_DUA), 4));
        compra.setNumero(recortar(texto(c, NUMERO), 20));
        compra.setNumeroFinal(recortar(texto(c, NUMERO_FINAL), 20));

        compra.setTipoDocProveedor(recortar(texto(c, PROVEEDOR_TIPO_DOC), 4));
        compra.setNumDocProveedor(recortar(texto(c, PROVEEDOR_NRO_DOC), 20));
        compra.setRazonSocialProveedor(recortar(texto(c, PROVEEDOR_NOMBRE), 255));

        compra.setBaseGravadaDG(monto(texto(c, BI_DG), numeroLinea));
        compra.setIgvDG(monto(texto(c, IGV_DG), numeroLinea));
        compra.setBaseGravadaDGNG(monto(texto(c, BI_DGNG), numeroLinea));
        compra.setIgvDGNG(monto(texto(c, IGV_DGNG), numeroLinea));
        compra.setBaseGravadaDNG(monto(texto(c, BI_DNG), numeroLinea));
        compra.setIgvDNG(monto(texto(c, IGV_DNG), numeroLinea));
        compra.setValorNoGravado(monto(texto(c, VALOR_NG), numeroLinea));
        compra.setIsc(monto(texto(c, ISC), numeroLinea));
        compra.setIcbper(monto(texto(c, ICBPER), numeroLinea));
        compra.setOtrosTributos(monto(texto(c, OTROS_TRIBUTOS), numeroLinea));
        compra.setTotal(monto(texto(c, TOTAL), numeroLinea));
        compra.setMoneda(recortar(texto(c, MONEDA), 3));
        compra.setTipoCambio(monto(texto(c, TIPO_CAMBIO), numeroLinea));

        compra.setFechaEmisionModificado(fecha(texto(c, MOD_FECHA_EMISION), numeroLinea));
        compra.setTipoComprobanteModificado(recortar(texto(c, MOD_TIPO_CP), 4));
        compra.setSerieModificado(recortar(texto(c, MOD_SERIE), 20));
        compra.setCodDamDsiModificado(recortar(texto(c, MOD_COD_DAM_DSI), 20));
        compra.setNumeroModificado(recortar(texto(c, MOD_NUMERO), 20));

        compra.setImb(monto(texto(c, IMB), numeroLinea));
        compra.setCarOriginal(recortar(texto(c, CAR_ORIGINAL), 40));
        compra.setDetraccion(recortar(texto(c, DETRACCION), 20));
        compra.setTipoNota(recortar(texto(c, TIPO_NOTA), 4));
        compra.setEstadoComprobante(recortar(texto(c, ESTADO_COMPROBANTE), 4));
        compra.setIncal(recortar(texto(c, INCAL), 4));
        return compra;
    }

}
