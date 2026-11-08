package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Claves privadas generadas por nosotros mientras la empresa tramita el certificado. El adaptador las cifra. */
public interface SolicitudCertificadoRepository {

    /** Guarda la clave y reemplaza la pendiente del mismo CUIT y ambiente, si había. */
    void guardar(UUID tenantId, Ambiente ambiente, long cuit, String alias, byte[] clavePrivadaPem, Instant expira);

    /** Clave pendiente y no vencida del CUIT y ambiente. */
    Optional<byte[]> clavePendiente(UUID tenantId, Ambiente ambiente, long cuit, Instant ahora);

    void borrar(UUID tenantId, Ambiente ambiente, long cuit);

    /** Pedidos no vencidos, el más reciente primero. */
    List<SolicitudPendiente> pendientes(UUID tenantId, Instant ahora);

    record SolicitudPendiente(Ambiente ambiente, long cuit, String alias, Instant creadaEn, Instant expiraEn) {
    }
}
