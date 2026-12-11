package com.zam.sunat_service.entity;

import lombok.Getter;

/**
 * Libros del SIRE. Lo que cambia entre ventas y compras es el endpoint que genera el ticket y el código
 * de libro de la descarga; la consulta de tickets, la descarga y el token son los mismos.
 */
@Getter
public enum TipoLibroSire {

    // RVIE: Registro de Ventas e Ingresos Electrónico.
    VENTAS("140000", "ventas",
            "/rvie/propuesta/web/propuesta/{periodo}/exportapropuesta?codTipoArchivo=0"),
    // RCE: Registro de Compras Electrónico.
    COMPRAS("080000", "compras",
            "/rce/propuesta/web/propuesta/{periodo}/exportacioncomprobantepropuesta?codTipoArchivo=0&codOrigenEnvio=2");

    // codLibro del servicio de descarga (archivoreporte).
    private final String codLibro;
    private final String descripcion;
    // Ruta (relativa a sunat.sire.base-url) que solicita la propuesta del periodo y devuelve el ticket. 0 = TXT.
    private final String rutaGenerarTicket;

    TipoLibroSire(String codLibro, String descripcion, String rutaGenerarTicket) {
        this.codLibro = codLibro;
        this.descripcion = descripcion;
        this.rutaGenerarTicket = rutaGenerarTicket;
    }

}
