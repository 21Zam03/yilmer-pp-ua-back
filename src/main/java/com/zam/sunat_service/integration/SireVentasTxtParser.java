package com.zam.sunat_service.integration;

import com.zam.sunat_service.entity.ClientEntity;
import com.zam.sunat_service.entity.VentaSireEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;

import static com.zam.sunat_service.integration.SireArchivoTxt.*;

/**
 * Convierte el ZIP de la propuesta RVIE (servicio 5.17) en entidades VentaSireEntity, todo en memoria.
 * La lectura del ZIP es común con compras (ver SireArchivoTxt).
 * <p>
 * El TXT viene separado por "|" con una cabecera. Las columnas se ubican por el nombre de la cabecera
 * y, si no se reconoce, por la posición estándar del formato de exportación del RVIE:
 * 0 RUC | 1 Razón social | 2 Periodo | 3 CAR SUNAT | 4 Fecha de emisión | 5 Fecha Vcto/Pago |
 * 6 Tipo CP/Doc. | 7 Serie del CDP | 8 Nro CP o Doc. | 9 Nro final | 10 Tipo Doc Identidad |
 * 11 Nro Doc Identidad | 12 Apellidos y nombres / Razón social | 13 Valor exportación |
 * 14 BI Gravada | 15 Dscto BI | 16 IGV / IPM | ... | 25 Total CP | 26 Moneda | ...
 */
@Slf4j
@Component
public class SireVentasTxtParser {

    private enum Columna {
        CAR(3, "carsunat", "car"),
        FECHA_EMISION(4, "fechadeemision", "fechaemision", "fecemision"),
        TIPO_COMPROBANTE(6, "tipocpdoc", "tipocp", "tipocomprobante"),
        SERIE(7, "seriedelcdp", "seriecdp", "serie"),
        NUMERO(8, "nrocpodocnroinicialrango", "nrocpodoc", "nrocp", "numero"),
        CLIENTE_TIPO_DOC(10, "tipodocidentidad"),
        CLIENTE_NRO_DOC(11, "nrodocidentidad"),
        CLIENTE_NOMBRE(12, "apellidosnombresrazonsocial", "apellidosynombresrazonsocial", "razonsocialcliente"),
        BASE_IMPONIBLE(14, "bigravada", "baseimponible"),
        IGV(16, "igvipm", "igv"),
        IMPORTE_TOTAL(25, "totalcp", "importetotal");

        private final int posicionPorDefecto;
        private final List<String> nombres;

        Columna(int posicionPorDefecto, String... nombres) {
            this.posicionPorDefecto = posicionPorDefecto;
            this.nombres = List.of(nombres);
        }
    }

    public List<VentaSireEntity> parsear(byte[] archivo, ClientEntity client, String periodo) {
        List<String> lineas = leerLineas(archivo, client.getRuc(), periodo);
        if (lineas.isEmpty()) {
            return List.of();
        }

        Map<Columna, Integer> posiciones = resolverPosiciones(lineas.get(0));
        int columnasMinimas = Collections.max(posiciones.values()) + 1;

        // Por CAR: si SUNAT repitiera un comprobante, se queda la última aparición.
        Map<String, VentaSireEntity> ventas = new LinkedHashMap<>();
        int descartadas = 0;
        for (int i = 1; i < lineas.size(); i++) {
            String linea = lineas.get(i);
            if (linea.isBlank()) {
                continue;
            }
            String[] campos = linea.split("\\|", -1);
            String car = texto(campos, posiciones.get(Columna.CAR));
            if (campos.length < columnasMinimas || car == null) {
                descartadas++;
                log.warn("SIRE ventas {} {}: línea {} descartada (columnas={}, CAR={})",
                        client.getRuc(), periodo, i + 1, campos.length, car);
                continue;
            }
            ventas.put(car, mapear(campos, posiciones, car, client, periodo, i + 1));
        }

        if (descartadas > 0) {
            log.warn("SIRE ventas {} {}: {} líneas descartadas de {}", client.getRuc(), periodo, descartadas, lineas.size() - 1);
        }
        return new ArrayList<>(ventas.values());
    }

    private VentaSireEntity mapear(String[] campos, Map<Columna, Integer> pos, String car,
                                   ClientEntity client, String periodo, int numeroLinea) {
        VentaSireEntity venta = new VentaSireEntity();
        venta.setClient(client);
        venta.setPeriodo(periodo);
        venta.setCarSunat(car);
        venta.setFechaEmision(fecha(texto(campos, pos.get(Columna.FECHA_EMISION)), numeroLinea));
        venta.setTipoComprobante(recortar(texto(campos, pos.get(Columna.TIPO_COMPROBANTE)), 4));
        venta.setSerie(recortar(texto(campos, pos.get(Columna.SERIE)), 20));
        venta.setNumero(recortar(texto(campos, pos.get(Columna.NUMERO)), 20));
        venta.setClienteTipoDoc(recortar(texto(campos, pos.get(Columna.CLIENTE_TIPO_DOC)), 4));
        venta.setClienteNroDoc(recortar(texto(campos, pos.get(Columna.CLIENTE_NRO_DOC)), 20));
        venta.setClienteNombre(recortar(texto(campos, pos.get(Columna.CLIENTE_NOMBRE)), 255));
        venta.setBaseImponible(montoOCero(texto(campos, pos.get(Columna.BASE_IMPONIBLE)), numeroLinea));
        venta.setIgv(montoOCero(texto(campos, pos.get(Columna.IGV)), numeroLinea));
        venta.setImporteTotal(montoOCero(texto(campos, pos.get(Columna.IMPORTE_TOTAL)), numeroLinea));
        return venta;
    }

    // Montos sin dato = 0, para que los totales del periodo cuadren.
    private BigDecimal montoOCero(String valor, int numeroLinea) {
        BigDecimal monto = monto(valor, numeroLinea);
        return monto != null ? monto : BigDecimal.ZERO;
    }

    private Map<Columna, Integer> resolverPosiciones(String cabecera) {
        List<String> nombres = Arrays.stream(cabecera.split("\\|", -1)).map(this::normalizar).toList();
        Map<Columna, Integer> posiciones = new EnumMap<>(Columna.class);
        for (Columna columna : Columna.values()) {
            int posicion = columna.nombres.stream()
                    .mapToInt(nombres::indexOf)
                    .filter(i -> i >= 0)
                    .findFirst()
                    .orElse(columna.posicionPorDefecto);
            posiciones.put(columna, posicion);
        }
        return posiciones;
    }

    // "Fecha de emisión" -> "fechadeemision"; "IGV / IPM" -> "igvipm".
    private String normalizar(String valor) {
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

}
