package com.facturacion.application.usecase;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.ConsultarFacturaUseCase;
import com.facturacion.application.port.in.FacturaNoEncontradaException;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.application.port.out.FacturaRepository;
import java.util.UUID;

public class ConsultarFacturaService implements ConsultarFacturaUseCase {

    private final FacturaRepository facturas;

    public ConsultarFacturaService(FacturaRepository facturas) {
        this.facturas = facturas;
    }

    @Override
    public ResultadoEmision obtener(ContextoTenant contexto, UUID facturaId) {
        return facturas.buscar(contexto, facturaId)
                .map(ResultadoEmision::desde)
                .orElseThrow(() -> new FacturaNoEncontradaException(facturaId));
    }
}
