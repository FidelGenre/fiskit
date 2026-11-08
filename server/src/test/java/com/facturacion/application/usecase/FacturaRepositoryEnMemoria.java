package com.facturacion.application.usecase;

import static com.facturacion.domain.factura.EstadoFactura.AUTHORIZED;
import static com.facturacion.domain.factura.EstadoFactura.PENDING;
import static com.facturacion.domain.factura.EstadoFactura.PROCESSING;
import static com.facturacion.domain.factura.EstadoFactura.RECONCILING;
import static com.facturacion.domain.factura.EstadoFactura.REJECTED;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.IdempotenciaConflictoException;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.domain.factura.MensajeAutoridad;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Doble del repositorio con las mismas transiciones permitidas que el adaptador JDBC. */
class FacturaRepositoryEnMemoria implements FacturaRepository {

    final Map<UUID, Factura> facturas = new HashMap<>();
    final List<String> historial = new ArrayList<>();
    private final Map<String, UUID> porClave = new HashMap<>();
    private final Map<UUID, DatosFactura> datosPorFactura = new HashMap<>();
    private final Map<UUID, ContextoTenant> contextoPorFactura = new HashMap<>();

    @Override
    public Factura registrar(ContextoTenant contexto, UUID credencialId, String idempotencyKey, DatosFactura datos) {
        if (idempotencyKey != null && porClave.containsKey(idempotencyKey)) {
            UUID id = porClave.get(idempotencyKey);
            if (!datosPorFactura.get(id).equals(datos)) {
                throw new IdempotenciaConflictoException(idempotencyKey);
            }
            return facturas.get(id);
        }
        Factura nueva = new Factura(UUID.randomUUID(), PENDING, datos.puntoVenta(), datos.tipo(),
                null, null, null, List.of(), List.of());
        facturas.put(nueva.id(), nueva);
        datosPorFactura.put(nueva.id(), datos);
        contextoPorFactura.put(nueva.id(), contexto);
        if (idempotencyKey != null) {
            porClave.put(idempotencyKey, nueva.id());
        }
        historial.add("CREATED");
        return nueva;
    }

    @Override
    public Factura obtener(UUID tenantId, UUID facturaId) {
        return facturas.get(facturaId);
    }

    @Override
    public java.util.Optional<Factura> buscar(ContextoTenant contexto, UUID facturaId) {
        return java.util.Optional.ofNullable(facturas.get(facturaId));
    }

    @Override
    public Factura asignarNumero(UUID tenantId, UUID facturaId, long numero) {
        return transicionar(facturaId, Set.of(PENDING), PROCESSING, f -> con(f, PROCESSING, numero, null, null, List.of(), List.of()));
    }

    @Override
    public Factura registrarAutorizacion(UUID tenantId, UUID facturaId, long numero, String cae,
            LocalDate caeVencimiento, List<MensajeAutoridad> observaciones) {
        return transicionar(facturaId, Set.of(PROCESSING, RECONCILING), AUTHORIZED,
                f -> con(f, AUTHORIZED, numero, cae, caeVencimiento, observaciones, List.of()));
    }

    @Override
    public Factura registrarRechazo(UUID tenantId, UUID facturaId, List<MensajeAutoridad> errores,
            List<MensajeAutoridad> observaciones) {
        return transicionar(facturaId, Set.of(PROCESSING), REJECTED,
                f -> con(f, REJECTED, null, null, null, observaciones, errores));
    }

    @Override
    public Factura marcarParaReconciliar(UUID tenantId, UUID facturaId, String motivo) {
        return transicionar(facturaId, Set.of(PROCESSING), RECONCILING,
                f -> con(f, RECONCILING, f.numero(), null, null, List.of(), List.of()));
    }

    @Override
    public Factura liberarNumero(UUID tenantId, UUID facturaId, String motivo) {
        return transicionar(facturaId, Set.of(PROCESSING, RECONCILING), PENDING,
                f -> con(f, PENDING, null, null, null, List.of(), List.of()));
    }

    @Override
    public void registrarFallo(UUID tenantId, UUID facturaId, String operacionAutoridad, String codigo, String mensaje) {
        historial.add("AUTHORITY_ERROR " + operacionAutoridad);
    }

    /** Ignora la antigüedad: en estos tests todas las facturas en curso se consideran abandonadas. */
    @Override
    public List<FacturaPorReconciliar> buscarPorReconciliar(java.time.Instant antesDe, int limite) {
        return facturas.values().stream()
                .filter(f -> f.estado() == PROCESSING || f.estado() == RECONCILING)
                .limit(limite)
                .map(f -> {
                    DatosFactura datos = datosPorFactura.get(f.id());
                    ContextoTenant contexto = contextoPorFactura.get(f.id());
                    return new FacturaPorReconciliar(contexto.tenantId(), f.id(), contexto.ambiente(),
                            datos.puntoVenta(), datos.tipo(), datos.receptor().tipoDocumento().codigo(),
                            datos.receptor().numeroDocumento(), datos.fecha(), datos.importes().total());
                })
                .toList();
    }

    private Factura transicionar(UUID id, Set<EstadoFactura> permitidos, EstadoFactura nuevo, UnaryOperator<Factura> cambio) {
        Factura actual = facturas.get(id);
        if (!permitidos.contains(actual.estado())) {
            throw new IllegalStateException("Transición no permitida: " + actual.estado() + " a " + nuevo);
        }
        Factura cambiada = cambio.apply(actual);
        facturas.put(id, cambiada);
        historial.add(actual.estado() + "->" + nuevo);
        return cambiada;
    }

    private static Factura con(Factura f, EstadoFactura estado, Long numero, String cae, LocalDate vencimiento,
            List<MensajeAutoridad> observaciones, List<MensajeAutoridad> errores) {
        return new Factura(f.id(), estado, f.puntoVenta(), f.tipo(), numero, cae, vencimiento, observaciones, errores);
    }
}
