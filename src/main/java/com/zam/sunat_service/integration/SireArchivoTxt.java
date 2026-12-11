package com.zam.sunat_service.integration;

import com.zam.sunat_service.exceptions.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Lectura común de los archivos descargados del SIRE (servicio 5.17), usada por los parsers de ventas (RVIE)
 * y compras (RCE): convierte el ZIP en las líneas del TXT y ofrece los helpers para leer sus campos.
 */
@Slf4j
public final class SireArchivoTxt {

    // Protección ante un ZIP malformado o malicioso: el TXT se lee completo en memoria.
    private static final long MAX_TXT_BYTES = 200L * 1024 * 1024;
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ISO_LOCAL_DATE
    );
    private static final Pattern BASE64 = Pattern.compile("^[A-Za-z0-9+/=\\r\\n]+$");
    // Diagnóstico: cabecera + primeras filas del TXT. Contiene datos de terceros (DNI/RUC, nombres, montos);
    // bajar a DEBUG cuando el formato esté validado.
    private static final int LINEAS_LOG = 5;

    private SireArchivoTxt() {
    }

    /**
     * Devuelve las líneas del TXT contenido en el archivo descargado (cabecera incluida).
     */
    public static List<String> leerLineas(byte[] archivo, String ruc, String periodo) {
        log.info("SIRE archivo {} {}: {} bytes | hex inicial: {} | texto inicial: {}",
                ruc, periodo, archivo.length, hexInicial(archivo), vistaPrevia(archivo));
        List<String> lineas = decodificar(obtenerTxt(archivo, 0));
        logContenidoTxt(lineas, ruc, periodo);
        return lineas;
    }

    // ---------- Helpers de campos ----------

    // Vacío o guion = sin dato.
    public static String texto(String[] campos, int posicion) {
        if (posicion >= campos.length) {
            return null;
        }
        String valor = campos[posicion].trim();
        return valor.isEmpty() || valor.equals("-") ? null : valor;
    }

    public static String recortar(String valor, int max) {
        return valor == null || valor.length() <= max ? valor : valor.substring(0, max);
    }

    // Sin dato = null.
    public static BigDecimal monto(String valor, int numeroLinea) {
        if (valor == null) {
            return null;
        }
        try {
            return new BigDecimal(valor.replace(",", ""));
        } catch (NumberFormatException e) {
            throw new BusinessException("Monto inválido en la línea " + numeroLinea + " del archivo de SUNAT: " + valor);
        }
    }

    public static LocalDate fecha(String valor, int numeroLinea) {
        if (valor == null) {
            return null;
        }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(valor, format);
            } catch (DateTimeParseException ignored) {
                // se prueba el siguiente formato
            }
        }
        throw new BusinessException("Fecha inválida en la línea " + numeroLinea + " del archivo de SUNAT: " + valor);
    }

    // ---------- Lectura del archivo ----------

    /**
     * Lo esperado es un ZIP, pero se aceptan otras formas en que SUNAT puede entregar el archivo:
     * ZIP en Base64, gzip o el TXT plano. Si no se reconoce, el error incluye el inicio del contenido.
     */
    private static byte[] obtenerTxt(byte[] contenido, int profundidad) {
        if (empiezaCon(contenido, 0x50, 0x4B)) { // "PK"
            return extraerTxt(contenido);
        }
        if (empiezaCon(contenido, 0x1F, 0x8B)) {
            return obtenerTxt(gunzip(contenido), profundidad + 1);
        }

        String texto = new String(contenido, StandardCharsets.ISO_8859_1).strip();
        if (texto.startsWith("{") || texto.startsWith("[") || texto.startsWith("<")) {
            throw new BusinessException("SUNAT devolvió " + (texto.startsWith("<") ? "HTML" : "JSON")
                    + " en lugar del archivo: " + vistaPrevia(contenido));
        }
        if (profundidad == 0 && BASE64.matcher(texto).matches()) {
            try {
                return obtenerTxt(Base64.getMimeDecoder().decode(texto), profundidad + 1);
            } catch (IllegalArgumentException ignored) {
                // no era Base64; se evalúa como texto
            }
        }
        if (texto.contains("|")) {
            log.info("SIRE: el archivo descargado es un TXT sin comprimir");
            return contenido;
        }
        throw new BusinessException("El archivo descargado de SUNAT no tiene un formato reconocido ("
                + contenido.length + " bytes): " + vistaPrevia(contenido));
    }

    private static boolean empiezaCon(byte[] contenido, int b0, int b1) {
        return contenido.length >= 2 && (contenido[0] & 0xFF) == b0 && (contenido[1] & 0xFF) == b1;
    }

    private static byte[] gunzip(byte[] contenido) {
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(contenido))) {
            return gzip.readNBytes((int) MAX_TXT_BYTES);
        } catch (IOException e) {
            throw new BusinessException("No se pudo descomprimir el archivo (gzip) de SUNAT: " + e.getMessage());
        }
    }

    // Primeros 200 caracteres legibles, para diagnosticar qué devolvió SUNAT.
    private static String vistaPrevia(byte[] contenido) {
        String texto = new String(contenido, 0, Math.min(contenido.length, 200), StandardCharsets.ISO_8859_1);
        return "\"" + texto.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "?").replaceAll("\\s+", " ") + "\"";
    }

    /**
     * SUNAT antepone el marcador de "ZIP dividido" (PK 07 08) aunque el ZIP es de una sola parte.
     * ZipInputStream exige que el archivo empiece con la cabecera local (PK 03 04); si no, no ve entradas.
     * Por eso se lee desde la primera cabecera local.
     */
    private static int inicioPrimeraEntrada(byte[] zip) {
        for (int i = 0; i + 3 < zip.length && i < 1024; i++) {
            if (zip[i] == 0x50 && zip[i + 1] == 0x4B && zip[i + 2] == 0x03 && zip[i + 3] == 0x04) {
                return i;
            }
        }
        return 0;
    }

    private static byte[] extraerTxt(byte[] zip) {
        int inicio = inicioPrimeraEntrada(zip);
        if (inicio > 0) {
            log.info("SIRE ZIP: se omiten {} byte(s) previos a la primera entrada ({})", inicio,
                    hexInicial(Arrays.copyOf(zip, inicio)));
        }
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip, inicio, zip.length - inicio))) {
            ZipEntry entry;
            int entradas = 0;
            byte[] txt = null;
            // Recorre todo el ZIP para dejar en el log todas las entradas, aunque solo se use el primer .txt.
            while ((entry = zis.getNextEntry()) != null) {
                entradas++;
                boolean esTxt = !entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".txt");
                if (esTxt && txt == null) {
                    txt = leerEntrada(zis, entry.getName());
                    log.info("SIRE ZIP entrada {}: {} ({} bytes descomprimido) <- se usa esta", entradas, entry.getName(), txt.length);
                } else {
                    log.info("SIRE ZIP entrada {}: {}{} (tamaño declarado {} bytes)", entradas, entry.getName(),
                            entry.isDirectory() ? " [carpeta]" : "", entry.getSize());
                }
            }
            log.info("SIRE ZIP: {} entrada(s) en total", entradas);
            if (txt != null) {
                return txt;
            }
            throw new BusinessException(entradas > 0
                    ? "El ZIP descargado de SUNAT no contiene un archivo .txt"
                    : "El archivo descargado de SUNAT no es un ZIP válido: " + vistaPrevia(zip));
        } catch (IOException e) {
            throw new BusinessException("No se pudo leer el ZIP descargado de SUNAT: " + e.getMessage());
        }
    }

    private static byte[] leerEntrada(ZipInputStream zis, String nombre) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int leidos;
        while ((leidos = zis.read(buffer)) != -1) {
            total += leidos;
            if (total > MAX_TXT_BYTES) {
                throw new BusinessException("El archivo " + nombre + " supera el tamaño máximo permitido");
            }
            out.write(buffer, 0, leidos);
        }
        return out.toByteArray();
    }

    // SUNAT suele generar UTF-8, pero algunos archivos vienen en ISO-8859-1 (tildes y Ñ en razones sociales).
    private static List<String> decodificar(byte[] txt) {
        String contenido;
        try {
            contenido = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(txt))
                    .toString();
        } catch (CharacterCodingException e) {
            contenido = new String(txt, StandardCharsets.ISO_8859_1);
        }
        if (contenido.startsWith("﻿")) {
            contenido = contenido.substring(1);
        }
        return contenido.lines().toList();
    }

    private static void logContenidoTxt(List<String> lineas, String ruc, String periodo) {
        log.info("SIRE TXT {} {}: {} línea(s) incluida la cabecera", ruc, periodo, lineas.size());
        for (int i = 0; i < Math.min(lineas.size(), LINEAS_LOG + 1); i++) {
            String linea = lineas.get(i);
            log.info("SIRE TXT línea {} ({} columnas): {}", i + 1, linea.split("\\|", -1).length, linea);
        }
        if (lineas.size() > LINEAS_LOG + 1) {
            log.info("SIRE TXT ... {} línea(s) más", lineas.size() - LINEAS_LOG - 1);
        }
    }

    private static String hexInicial(byte[] contenido) {
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < Math.min(contenido.length, 16); i++) {
            hex.append(String.format("%02X ", contenido[i]));
        }
        return hex.toString().trim();
    }

}
