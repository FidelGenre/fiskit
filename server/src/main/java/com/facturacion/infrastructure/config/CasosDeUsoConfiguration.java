package com.facturacion.infrastructure.config;

import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import com.facturacion.application.port.in.AutenticarPanelUseCase;
import com.facturacion.application.port.in.ConsultarFacturaUseCase;
import com.facturacion.application.port.in.ConsultarPanelUseCase;
import com.facturacion.application.port.in.EmitirFacturaUseCase;
import com.facturacion.application.port.in.GestionarApiKeysUseCase;
import com.facturacion.application.port.in.GestionarCredencialesUseCase;
import com.facturacion.application.port.in.ReconciliarFacturasUseCase;
import com.facturacion.application.usecase.ReconciliarFacturasService;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.PanelRepository;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.ContadorUsoPort;
import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.application.usecase.LimitarUsoService;
import com.facturacion.application.port.out.SesionRepository;
import com.facturacion.application.port.out.UsuarioRepository;
import com.facturacion.application.port.in.GestionarCuentaUseCase;
import com.facturacion.application.usecase.GestionarCuentaService;
import com.facturacion.application.port.out.ValidadorCertificadoPort;
import com.facturacion.application.usecase.AutenticarApiKeyService;
import com.facturacion.application.usecase.AutenticarPanelService;
import com.facturacion.application.usecase.ConsultarFacturaService;
import com.facturacion.application.usecase.ConsultarPanelService;
import com.facturacion.application.usecase.EmitirFacturaService;
import com.facturacion.application.usecase.GestionarApiKeysService;
import com.facturacion.application.usecase.GestionarCredencialesService;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.in.RecuperarCuentaUseCase;
import com.facturacion.application.port.out.AdminRepository;
import com.facturacion.application.port.out.BandejaEmailPort;
import com.facturacion.application.port.out.PlataformaRepository;
import com.facturacion.application.port.out.TokenEmailRepository;
import com.facturacion.application.usecase.AdministrarPlataformaService;
import com.facturacion.application.usecase.NotificadorCuenta;
import com.facturacion.application.usecase.PlantillasEmail;
import com.facturacion.application.usecase.RecuperarCuentaService;
import com.facturacion.application.port.in.ConectarAutoridadUseCase;
import com.facturacion.application.port.out.ConfiguracionAutoridadRepository;
import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort;
import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.application.usecase.ConectarAutoridadService;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Crea los casos de uso; así la capa de aplicación no depende de Spring. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PanelProperties.class, ReconciliacionProperties.class, RateLimitProperties.class,
        AdminProperties.class})
public class CasosDeUsoConfiguration {

    @Bean
    public EmitirFacturaUseCase emitirFacturaUseCase(
            CredencialPort credenciales,
            AutenticacionAutoridadPort autenticacion,
            FacturacionAutoridadPort wsfe,
            FacturaRepository facturas,
            BloqueoNumeracionPort bloqueo) {
        return new EmitirFacturaService(credenciales, autenticacion, wsfe, facturas, bloqueo);
    }

    @Bean
    public ReconciliarFacturasUseCase reconciliarFacturasUseCase(
            CredencialPort credenciales,
            AutenticacionAutoridadPort autenticacion,
            FacturacionAutoridadPort wsfe,
            FacturaRepository facturas,
            BloqueoNumeracionPort bloqueo,
            Clock clock,
            ReconciliacionProperties properties) {
        return new ReconciliarFacturasService(credenciales, autenticacion, wsfe, facturas, bloqueo, clock,
                properties.minAge(), properties.batchSize());
    }

    @Bean
    public ConsultarFacturaUseCase consultarFacturaUseCase(FacturaRepository facturas) {
        return new ConsultarFacturaService(facturas);
    }

    @Bean
    public AutenticarApiKeyUseCase autenticarApiKeyUseCase(ApiKeyRepository apiKeys, Clock clock) {
        return new AutenticarApiKeyService(apiKeys, clock);
    }

    @Bean
    public AutenticarPanelUseCase autenticarPanelUseCase(SesionRepository sesiones, Clock clock,
            PanelProperties properties) {
        return new AutenticarPanelService(sesiones, clock, properties.internalToken());
    }

    @Bean
    public LimitarUsoUseCase limitarUsoUseCase(ContadorUsoPort contador, Clock clock, RateLimitProperties properties) {
        return new LimitarUsoService(contador, clock, properties.limites());
    }

    @Bean
    public NotificadorCuenta notificadorCuenta(TokenEmailRepository tokens, BandejaEmailPort bandeja, Clock clock,
            @Value("${app.product-name}") String producto, @Value("${app.dashboard-url}") String urlPanel) {
        return new NotificadorCuenta(tokens, bandeja, new PlantillasEmail(producto, urlPanel), clock);
    }

    @Bean
    public GestionarCuentaUseCase gestionarCuentaUseCase(UsuarioRepository usuarios, SesionRepository sesiones,
            HashContraseniaPort hash, NotificadorCuenta notificador, Clock clock, PanelProperties properties) {
        return new GestionarCuentaService(usuarios, sesiones, hash, notificador, clock, properties.sessionDuration());
    }

    @Bean
    public RecuperarCuentaUseCase recuperarCuentaUseCase(UsuarioRepository usuarios, SesionRepository sesiones,
            TokenEmailRepository tokens, HashContraseniaPort hash, NotificadorCuenta notificador, Clock clock) {
        return new RecuperarCuentaService(usuarios, sesiones, tokens, hash, notificador, clock);
    }

    @Bean
    public AdministrarPlataformaUseCase administrarPlataformaUseCase(AdminRepository admins,
            PlataformaRepository plataforma, HashContraseniaPort hash, Clock clock, AdminProperties properties) {
        return new AdministrarPlataformaService(admins, plataforma, hash, clock, properties.sessionDuration());
    }

    @Bean
    public GestionarCredencialesUseCase gestionarCredencialesUseCase(ValidadorCertificadoPort validador,
            CredencialRepository credenciales, SolicitudCertificadoRepository solicitudes, Clock clock) {
        return new GestionarCredencialesService(validador, credenciales, solicitudes, clock);
    }

    @Bean
    public ConectarAutoridadUseCase conectarAutoridadUseCase(GeneradorSolicitudCertificadoPort generador,
            SolicitudCertificadoRepository solicitudes, ConfiguracionAutoridadRepository configuracion,
            CredencialPort credenciales, CredencialRepository resumenes, AutenticacionAutoridadPort autenticacion,
            FacturacionAutoridadPort facturacion, Clock clock) {
        return new ConectarAutoridadService(generador, solicitudes, configuracion, credenciales, resumenes,
                autenticacion, facturacion, clock);
    }

    @Bean
    public GestionarApiKeysUseCase gestionarApiKeysUseCase(ApiKeyRepository apiKeys) {
        return new GestionarApiKeysService(apiKeys);
    }

    @Bean
    public ConsultarPanelUseCase consultarPanelUseCase(PanelRepository panel, Clock clock, PanelProperties properties) {
        return new ConsultarPanelService(panel, clock, properties.monthlyQuota());
    }
}
