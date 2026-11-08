package com.facturacion.application.port.out;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase.AccionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EmpresaAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EstadoEmpresa;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.ResumenPlataforma;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Datos de todas las empresas, para el panel de admin. Es lo único que lee entre empresas: lo hace
 * con un permiso de solo lectura que la base habilita por transacción.
 *
 * <p>Cross-company data for the admin panel, read with a read-only permission enabled per transaction.
 */
public interface PlataformaRepository {

    /** @param desde inicio del mes en curso, para contar las facturas del mes */
    ResumenPlataforma resumen(Instant desde);

    /** @param busqueda texto a buscar en el nombre o el email; vacío trae todas */
    List<EmpresaAdmin> empresas(String busqueda, Instant desde, int limite);

    Optional<EmpresaAdmin> empresa(UUID empresaId, Instant desde);

    /** Cambia el estado solo si hoy es {@code actual}. @return true si lo cambió */
    boolean cambiarEstado(UUID empresaId, EstadoEmpresa actual, EstadoEmpresa nuevo);

    void registrarAccion(UUID adminId, String accion, UUID empresaId, String detalle);

    List<AccionAdmin> acciones(int limite);
}
