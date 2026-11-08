package com.facturacion.application.usecase;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.application.port.out.ContadorUsoPort;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Límites de ventana fija: cuenta los pedidos de cada clave en ventanas consecutivas del mismo largo.
 * Es simple y cuesta una sola escritura por pedido; a cambio, en el borde entre dos ventanas pueden
 * entrar hasta el doble de pedidos en poco tiempo, algo aceptable para estos límites.
 *
 * <p>Fixed-window limits: counts each key's requests in consecutive windows of equal length. Simple
 * and one write per request; the trade-off is that up to twice the limit may pass around a window
 * boundary, which is acceptable here.
 */
public class LimitarUsoService implements LimitarUsoUseCase {

    /** Las ventanas más largas duran una hora; un día de margen alcanza para borrarlas. */
    private static final Duration CONSERVAR = Duration.ofDays(1);

    private final ContadorUsoPort contador;
    private final Clock clock;
    private final Limites limites;

    public LimitarUsoService(ContadorUsoPort contador, Clock clock, Limites limites) {
        this.contador = contador;
        this.clock = clock;
        this.limites = Objects.requireNonNull(limites, "limites");
    }

    @Override
    public Consumo api(ContextoTenant contexto) {
        Regla regla = contexto.ambiente() == Ambiente.LIVE ? limites.apiLive() : limites.apiTest();
        return consumir("api:" + contexto.tenantId() + ":" + contexto.ambiente(), regla);
    }

    @Override
    public Consumo login(String ip) {
        return consumir("login:" + huellaIp(ip), limites.login());
    }

    @Override
    public Consumo alta(String ip) {
        return consumir("signup:" + huellaIp(ip), limites.alta());
    }

    @Override
    public Consumo recuperacion(String ip) {
        return consumir("recovery:" + huellaIp(ip), limites.recuperacion());
    }

    @Override
    public void limpiar() {
        contador.borrarAnteriores(clock.instant().minus(CONSERVAR));
    }

    private Consumo consumir(String clave, Regla regla) {
        Instant ahora = clock.instant();
        long largo = regla.ventana().toMillis();
        Instant inicio = Instant.ofEpochMilli(Math.floorDiv(ahora.toEpochMilli(), largo) * largo);
        int usados = contador.registrar(clave, inicio);
        Duration reinicio = Duration.between(ahora, inicio.plusMillis(largo));
        return new Consumo(usados <= regla.maximo(), regla.maximo(), Math.max(0, regla.maximo() - usados), reinicio);
    }

    /**
     * Las IP son datos personales: se guarda un hash, no la IP. / IPs are personal data: only a hash
     * is stored.
     */
    private static String huellaIp(String ip) {
        String valor = ip == null || ip.isBlank() ? "desconocida" : ip.strip();
        return HexFormat.of().formatHex(AutenticarApiKeyService.sha256(valor)).substring(0, 32);
    }

    /** @param maximo pedidos permitidos por ventana / requests allowed per window */
    public record Regla(int maximo, Duration ventana) {

        public Regla {
            if (maximo < 1 || ventana == null || ventana.toMillis() < 1000) {
                throw new IllegalArgumentException("Regla de límite inválida: " + maximo + " por " + ventana);
            }
        }
    }

    public record Limites(Regla apiLive, Regla apiTest, Regla login, Regla alta, Regla recuperacion) {
    }
}
