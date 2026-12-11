package com.zam.sunat_service.service.impl;

import com.zam.sunat_service.entity.ClientEntity;
import com.zam.sunat_service.entity.EstadoTicketSire;
import com.zam.sunat_service.entity.TipoLibroSire;
import com.zam.sunat_service.exceptions.BusinessException;
import com.zam.sunat_service.exceptions.NotFoundException;
import com.zam.sunat_service.repository.ClientRepository;
import com.zam.sunat_service.repository.CompraSireRepository;
import com.zam.sunat_service.repository.ProgramacionSireRepository;
import com.zam.sunat_service.repository.TicketSireRepository;
import com.zam.sunat_service.repository.VentaSireRepository;
import com.zam.sunat_service.response.DashboardClientesResponse;
import com.zam.sunat_service.response.DashboardComprasResponse;
import com.zam.sunat_service.response.DashboardSireResponse;
import com.zam.sunat_service.response.DashboardSireResponse.Cobertura;
import com.zam.sunat_service.response.DashboardSireResponse.ErrorSincronizacion;
import com.zam.sunat_service.response.DashboardSireResponse.LiquidacionIgv;
import com.zam.sunat_service.response.DashboardSireResponse.ProgramacionItem;
import com.zam.sunat_service.response.DashboardSireResponse.Programaciones;
import com.zam.sunat_service.response.DashboardSireResponse.Sincronizaciones;
import com.zam.sunat_service.response.DashboardTendenciaResponse;
import com.zam.sunat_service.response.DashboardTopClienteResponse;
import com.zam.sunat_service.response.VentasSireResumenResponse;
import com.zam.sunat_service.service.DashboardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DashboardServiceImpl implements DashboardService {

    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("yyyyMM");
    private static final int MESES_TENDENCIA = 12;
    private static final int DIAS_SINCRONIZACIONES = 7;
    private static final int TOP_CLIENTES = 5;
    private static final int MAX_ITEMS_LISTA = 5;
    // Estados en los que el libro del periodo quedó sincronizado (con o sin comprobantes).
    private static final List<EstadoTicketSire> ESTADOS_SINCRONIZADO =
            List.of(EstadoTicketSire.COMPLETADO, EstadoTicketSire.VACIO_SIN_MOVIMIENTOS);

    private final ClientRepository clientRepository;
    private final VentaSireRepository ventaRepository;
    private final CompraSireRepository compraRepository;
    private final TicketSireRepository ticketRepository;
    private final ProgramacionSireRepository programacionRepository;

    @Autowired
    public DashboardServiceImpl(ClientRepository clientRepository,
                                VentaSireRepository ventaRepository,
                                CompraSireRepository compraRepository,
                                TicketSireRepository ticketRepository,
                                ProgramacionSireRepository programacionRepository) {
        this.clientRepository = clientRepository;
        this.ventaRepository = ventaRepository;
        this.compraRepository = compraRepository;
        this.ticketRepository = ticketRepository;
        this.programacionRepository = programacionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardClientesResponse obtenerResumenClientes() {
        long activos = clientRepository.countByEnabled(true);
        long inactivos = clientRepository.countByEnabled(false);
        return new DashboardClientesResponse(activos + inactivos, activos, inactivos,
                clientRepository.countActivosSinCredencialesApi());
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardSireResponse obtenerResumenSire(String periodoParam, String rucParam) {
        YearMonth mes = resolverPeriodo(periodoParam);
        String periodo = mes.format(PERIODO);

        // Filtro opcional por cliente: se valida que exista para no devolver un dashboard vacío por un RUC mal escrito.
        String ruc = rucParam == null || rucParam.isBlank() ? null : rucParam.trim();
        String razonSocial = null;
        if (ruc != null) {
            String rucBuscado = ruc;
            ClientEntity client = clientRepository.findByRuc(rucBuscado)
                    .orElseThrow(() -> new NotFoundException("No existe un cliente con el RUC " + rucBuscado));
            razonSocial = client.getBusinessName();
        }

        VentasSireResumenResponse ventas = ventaRepository.resumenPeriodo(periodo, ruc);
        DashboardComprasResponse compras = compraRepository.resumenPeriodo(periodo, ruc);
        List<DashboardTopClienteResponse> top = ruc != null
                ? List.of()
                : ventaRepository.topClientes(periodo, PageRequest.of(0, TOP_CLIENTES));

        return new DashboardSireResponse(
                periodo,
                ruc,
                razonSocial,
                ventas,
                ventaRepository.countClientesConVentas(periodo, ruc),
                compras,
                liquidacion(ventas, compras),
                new Cobertura(
                        ticketRepository.countClientesSincronizados(periodo, TipoLibroSire.VENTAS, ESTADOS_SINCRONIZADO, ruc),
                        ticketRepository.countClientesSincronizados(periodo, TipoLibroSire.COMPRAS, ESTADOS_SINCRONIZADO, ruc)
                ),
                top,
                tendencia(mes, ruc),
                sincronizaciones(),
                programaciones()
        );
    }

    // Por defecto el mes anterior. No se aceptan meses futuros: aún no tienen propuesta en SUNAT.
    private YearMonth resolverPeriodo(String periodo) {
        if (periodo == null || periodo.isBlank()) {
            return YearMonth.now().minusMonths(1);
        }
        YearMonth mes;
        try {
            mes = YearMonth.parse(periodo.trim(), PERIODO);
        } catch (DateTimeParseException e) {
            throw new BusinessException("El periodo debe tener el formato yyyyMM (ej. 202610)");
        }
        if (mes.isAfter(YearMonth.now())) {
            throw new BusinessException("No se puede consultar un periodo futuro (" + periodo.trim() + ")");
        }
        return mes;
    }

    private LiquidacionIgv liquidacion(VentasSireResumenResponse ventas, DashboardComprasResponse compras) {
        BigDecimal ventasSinIgv = ventas.importeTotal().subtract(ventas.igv());
        return new LiquidacionIgv(
                ventas.igv(),
                compras.igvCredito(),
                ventas.igv().subtract(compras.igvCredito()),
                ventasSinIgv,
                compras.costoSinIgv(),
                ventasSinIgv.subtract(compras.costoSinIgv())
        );
    }

    // 12 meses hasta el periodo consultado; rellena con cero los meses sin datos.
    private List<DashboardTendenciaResponse> tendencia(YearMonth hasta, String ruc) {
        YearMonth desde = hasta.minusMonths(MESES_TENDENCIA - 1L);
        String desdeTxt = desde.format(PERIODO);
        String hastaTxt = hasta.format(PERIODO);
        Map<String, DashboardTendenciaResponse> porPeriodo = ventaRepository
                .tendencia(desdeTxt, hastaTxt, ruc).stream()
                .collect(Collectors.toMap(DashboardTendenciaResponse::periodo, Function.identity()));

        Map<String, BigDecimal> comprasPorPeriodo = new HashMap<>();
        for (Object[] fila : compraRepository.tendencia(desdeTxt, hastaTxt, ruc)) {
            comprasPorPeriodo.put((String) fila[0], aBigDecimal(fila[1]));
        }

        List<DashboardTendenciaResponse> meses = new ArrayList<>(MESES_TENDENCIA);
        for (YearMonth mes = desde; !mes.isAfter(hasta); mes = mes.plusMonths(1)) {
            String p = mes.format(PERIODO);
            DashboardTendenciaResponse ventasMes = porPeriodo.getOrDefault(p, new DashboardTendenciaResponse(p, 0, BigDecimal.ZERO, 0));
            meses.add(ventasMes.withCompras(comprasPorPeriodo.getOrDefault(p, BigDecimal.ZERO)));
        }
        return meses;
    }

    private BigDecimal aBigDecimal(Object valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal numero = valor instanceof BigDecimal bd ? bd : new BigDecimal(valor.toString());
        return numero.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private Sincronizaciones sincronizaciones() {
        Map<EstadoTicketSire, Long> porEstado = new EnumMap<>(EstadoTicketSire.class);
        for (Object[] fila : ticketRepository.contarPorEstadoDesde(LocalDateTime.now().minusDays(DIAS_SINCRONIZACIONES))) {
            porEstado.put((EstadoTicketSire) fila[0], (Long) fila[1]);
        }
        Page<ErrorSincronizacion> errores = ticketRepository
                .findErroresVigentes(PageRequest.of(0, MAX_ITEMS_LISTA))
                .map(ErrorSincronizacion::from);

        return new Sincronizaciones(
                DIAS_SINCRONIZACIONES,
                porEstado.getOrDefault(EstadoTicketSire.PENDIENTE, 0L) + porEstado.getOrDefault(EstadoTicketSire.DESCARGANDO, 0L),
                porEstado.getOrDefault(EstadoTicketSire.COMPLETADO, 0L),
                porEstado.getOrDefault(EstadoTicketSire.VACIO_SIN_MOVIMIENTOS, 0L),
                porEstado.getOrDefault(EstadoTicketSire.ERROR, 0L),
                errores.getTotalElements(),
                errores.getContent()
        );
    }

    private Programaciones programaciones() {
        int maxErrores = ProgramacionSireServiceImpl.MAX_ERRORES_CONSECUTIVOS;
        return new Programaciones(
                programacionRepository.countActivas(),
                programacionRepository.countPausadas(maxErrores),
                programacionRepository.findProximas(PageRequest.of(0, MAX_ITEMS_LISTA)).stream().map(ProgramacionItem::from).toList(),
                programacionRepository.findPausadas(maxErrores, PageRequest.of(0, MAX_ITEMS_LISTA)).stream().map(ProgramacionItem::from).toList()
        );
    }

}
