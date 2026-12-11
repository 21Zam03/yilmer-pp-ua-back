package com.zam.sunat_service.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Comprobante de compra de la propuesta RCE descargada del SIRE (ver SireComprasTxtParser).
 * El contribuyente es el comprador (el cliente); el proveedor es a quien se le pagó.
 * Los montos sin dato en el TXT quedan en null.
 */
@Entity
@Table(name = "tb_compra_sire", indexes = {
        @Index(name = "idx_compra_sire_cliente_periodo", columnList = "id_cliente, periodo")
})
@Getter
@Setter
@NoArgsConstructor
public class CompraSireEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_compra")
    private Long compraId;

    // Al eliminar el cliente se eliminan sus compras (ON DELETE CASCADE en la FK).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ClientEntity client;

    // Periodo solicitado a SUNAT (yyyyMM).
    @Column(name = "periodo", length = 6, nullable = false)
    private String periodo;

    // --- Contribuyente (comprador), columnas 0-1 ---

    @Column(name = "ruc_contribuyente", length = 11)
    private String rucContribuyente;

    @Column(name = "razon_social_contribuyente")
    private String razonSocialContribuyente;

    // --- Comprobante ---

    // Código de Anotación Registral: identifica el comprobante en SUNAT.
    @Column(name = "car_sunat", length = 40)
    private String car;

    @Column(name = "fecha_emision")
    private LocalDate fechaEmision;

    @Column(name = "fecha_vencimiento")
    private LocalDate fechaVencimiento;

    @Column(name = "tipo_comprobante", length = 4)
    private String tipoComprobante;

    @Column(name = "serie", length = 20)
    private String serie;

    // Año de emisión de la DUA/DSI (solo importaciones).
    @Column(name = "anio_dua", length = 4)
    private String anioDua;

    @Column(name = "numero", length = 20)
    private String numero;

    @Column(name = "numero_final", length = 20)
    private String numeroFinal;

    // --- Proveedor, columnas 11-13 ---

    @Column(name = "tipo_doc_proveedor", length = 4)
    private String tipoDocProveedor;

    @Column(name = "num_doc_proveedor", length = 20)
    private String numDocProveedor;

    @Column(name = "razon_social_proveedor")
    private String razonSocialProveedor;

    // --- Montos ---

    // Adquisiciones gravadas destinadas a operaciones gravadas.
    @Column(name = "base_gravada_dg", precision = 15, scale = 2)
    private BigDecimal baseGravadaDG;

    @Column(name = "igv_dg", precision = 15, scale = 2)
    private BigDecimal igvDG;

    // Destinadas a operaciones gravadas y no gravadas.
    @Column(name = "base_gravada_dgng", precision = 15, scale = 2)
    private BigDecimal baseGravadaDGNG;

    @Column(name = "igv_dgng", precision = 15, scale = 2)
    private BigDecimal igvDGNG;

    // Destinadas a operaciones no gravadas.
    @Column(name = "base_gravada_dng", precision = 15, scale = 2)
    private BigDecimal baseGravadaDNG;

    @Column(name = "igv_dng", precision = 15, scale = 2)
    private BigDecimal igvDNG;

    @Column(name = "valor_no_gravado", precision = 15, scale = 2)
    private BigDecimal valorNoGravado;

    @Column(name = "isc", precision = 15, scale = 2)
    private BigDecimal isc;

    @Column(name = "icbper", precision = 15, scale = 2)
    private BigDecimal icbper;

    @Column(name = "otros_tributos", precision = 15, scale = 2)
    private BigDecimal otrosTributos;

    @Column(name = "total", precision = 15, scale = 2)
    private BigDecimal total;

    @Column(name = "moneda", length = 3)
    private String moneda;

    @Column(name = "tipo_cambio", precision = 10, scale = 3)
    private BigDecimal tipoCambio;

    // --- Documento modificado (notas de crédito/débito) ---

    @Column(name = "fecha_emision_mod")
    private LocalDate fechaEmisionModificado;

    @Column(name = "tipo_comprobante_mod", length = 4)
    private String tipoComprobanteModificado;

    @Column(name = "serie_mod", length = 20)
    private String serieModificado;

    @Column(name = "cod_dam_dsi_mod", length = 20)
    private String codDamDsiModificado;

    @Column(name = "numero_mod", length = 20)
    private String numeroModificado;

    // --- Otros ---

    @Column(name = "imb", precision = 15, scale = 2)
    private BigDecimal imb;

    @Column(name = "car_original", length = 40)
    private String carOriginal;

    @Column(name = "detraccion", length = 20)
    private String detraccion;

    @Column(name = "tipo_nota", length = 4)
    private String tipoNota;

    @Column(name = "estado_comprobante", length = 4)
    private String estadoComprobante;

    @Column(name = "incal", length = 4)
    private String incal;

    @Column(name = "fecha_sincronizacion", nullable = false)
    private LocalDateTime fechaSincronizacion;

    @PrePersist
    public void prePersist() {
        fechaSincronizacion = LocalDateTime.now();
    }

}
