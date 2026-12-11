package com.zam.sunat_service.repository;

import com.zam.sunat_service.entity.ClientEntity;
import com.zam.sunat_service.entity.CompraSireEntity;
import com.zam.sunat_service.response.ComprasSireResumenResponse;
import com.zam.sunat_service.response.DashboardComprasResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CompraSireRepository extends JpaRepository<CompraSireEntity, Long> {

    // DELETE masivo en una sola sentencia (el deleteBy derivado borraría fila por fila).
    @Modifying
    @Query("DELETE FROM CompraSireEntity c WHERE c.client = :client AND c.periodo = :periodo")
    int deleteByClientAndPeriodo(@Param("client") ClientEntity client, @Param("periodo") String periodo);

    @Query("""
    SELECT c FROM CompraSireEntity c
    WHERE c.client = :client
      AND c.periodo = :periodo
      AND (
            :searchKey IS NULL
            OR LOWER(c.razonSocialProveedor) LIKE LOWER(CONCAT('%', :searchKey, '%'))
            OR c.numDocProveedor LIKE CONCAT('%', :searchKey, '%')
            OR LOWER(c.serie) LIKE LOWER(CONCAT('%', :searchKey, '%'))
            OR c.numero LIKE CONCAT('%', :searchKey, '%')
      )
    """)
    Page<CompraSireEntity> findByFilters(
            @Param("client") ClientEntity client,
            @Param("periodo") String periodo,
            @Param("searchKey") String searchKey,
            Pageable pageable
    );

    // Base imponible e IGV suman los tres destinos (DG, DGNG y DNG).
    @Query("""
    SELECT new com.zam.sunat_service.response.ComprasSireResumenResponse(
            COUNT(c),
            SUM(COALESCE(c.baseGravadaDG, 0) + COALESCE(c.baseGravadaDGNG, 0) + COALESCE(c.baseGravadaDNG, 0)),
            SUM(COALESCE(c.igvDG, 0) + COALESCE(c.igvDGNG, 0) + COALESCE(c.igvDNG, 0)),
            SUM(c.valorNoGravado),
            SUM(c.total))
    FROM CompraSireEntity c
    WHERE c.client = :client AND c.periodo = :periodo
    """)
    ComprasSireResumenResponse resumen(@Param("client") ClientEntity client, @Param("periodo") String periodo);

    // --- Dashboard: todos los clientes, o solo uno si se pasa :ruc. Montos convertidos a soles. ---

    // Factor a soles: 1 para PEN (o sin moneda); si no, el tipo de cambio del comprobante.
    String A_SOLES = "(CASE WHEN c.moneda IS NULL OR c.moneda = 'PEN' THEN 1 ELSE COALESCE(c.tipoCambio, 1) END)";

    /**
     * Crédito fiscal = IGV de las adquisiciones destinadas a operaciones gravadas (DG) y a gravadas y no gravadas
     * (DGNG, tomado completo: no se aplica la prorrata). El IGV de DNG no da crédito.
     */
    @Query("""
    SELECT new com.zam.sunat_service.response.DashboardComprasResponse(
            COUNT(c),
            SUM((COALESCE(c.igvDG, 0) + COALESCE(c.igvDGNG, 0)) * """ + A_SOLES + """
            ),
            SUM(COALESCE(c.total, 0) * """ + A_SOLES + """
            ))
    FROM CompraSireEntity c
    WHERE c.periodo = :periodo AND (:ruc IS NULL OR c.client.ruc = :ruc)
    """)
    DashboardComprasResponse resumenPeriodo(@Param("periodo") String periodo, @Param("ruc") String ruc);

    /** Filas [periodo (String), total en soles (BigDecimal)]. */
    @Query("""
    SELECT c.periodo, SUM(COALESCE(c.total, 0) * """ + A_SOLES + """
    )
    FROM CompraSireEntity c
    WHERE c.periodo BETWEEN :desde AND :hasta AND (:ruc IS NULL OR c.client.ruc = :ruc)
    GROUP BY c.periodo
    """)
    List<Object[]> tendencia(@Param("desde") String desde, @Param("hasta") String hasta, @Param("ruc") String ruc);

}
