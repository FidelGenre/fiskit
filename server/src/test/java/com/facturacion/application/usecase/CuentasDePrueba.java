package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.AccionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EmpresaAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EstadoEmpresa;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.PerfilAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.ResumenPlataforma;
import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.out.AdminRepository;
import com.facturacion.application.port.out.BandejaEmailPort;
import com.facturacion.application.port.out.EmailYaRegistradoException;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.PlataformaRepository;
import com.facturacion.application.port.out.SesionRepository;
import com.facturacion.application.port.out.TokenEmailRepository;
import com.facturacion.application.port.out.UsuarioRepository;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dobles en memoria para los tests de cuentas, recuperación y admin.
 *
 * <p>In-memory test doubles for account, recovery and admin tests.
 */
final class CuentasDePrueba {

    private CuentasDePrueba() {
    }

    /** Hash trivial y rápido: los tests no necesitan Argon2. */
    static final class HashDePrueba implements HashContraseniaPort {

        int verificaciones;

        @Override
        public String hashear(String contrasenia) {
            return "hash:" + contrasenia;
        }

        @Override
        public boolean coincide(String contrasenia, String hash) {
            verificaciones++;
            return hash.equals("hash:" + contrasenia);
        }
    }

    static final class Usuario {
        final UUID id = UUID.randomUUID();
        final UUID tenantId = UUID.randomUUID();
        final String empresa;
        final String nombre;
        final String email;
        String hash;
        boolean activo = true;
        boolean verificado;
        int fallos;
        Instant bloqueadoHasta;

        Usuario(String empresa, String nombre, String email, String hash) {
            this.empresa = empresa;
            this.nombre = nombre;
            this.email = email;
            this.hash = hash;
        }

        Perfil perfil() {
            return new Perfil(id, nombre, email, tenantId, empresa, verificado);
        }

        UsuarioParaIngreso paraIngreso() {
            return new UsuarioParaIngreso(id, hash, activo, bloqueadoHasta);
        }

        void fallo(int maximoFallos, Instant bloquearHasta) {
            if (fallos + 1 >= maximoFallos) {
                fallos = 0;
                bloqueadoHasta = bloquearHasta;
            } else {
                fallos++;
            }
        }
    }

    static final class UsuariosEnMemoria implements UsuarioRepository {

        final Map<String, Usuario> porEmail = new HashMap<>();

        @Override
        public Perfil registrarEmpresa(String empresa, String nombre, String email, String hashContrasenia) {
            if (porEmail.containsKey(email)) {
                throw new EmailYaRegistradoException();
            }
            Usuario usuario = new Usuario(empresa, nombre, email, hashContrasenia);
            porEmail.put(email, usuario);
            return usuario.perfil();
        }

        @Override
        public Optional<UsuarioParaIngreso> buscarParaIngreso(String email) {
            return Optional.ofNullable(porEmail.get(email)).map(Usuario::paraIngreso);
        }

        @Override
        public void registrarFallo(UUID usuarioId, int maximoFallos, Instant bloquearHasta) {
            porId(usuarioId).fallo(maximoFallos, bloquearHasta);
        }

        @Override
        public void registrarIngreso(UUID usuarioId) {
            Usuario u = porId(usuarioId);
            u.fallos = 0;
            u.bloqueadoHasta = null;
        }

        @Override
        public Optional<Perfil> perfil(UUID usuarioId) {
            return Optional.of(porId(usuarioId).perfil());
        }

        @Override
        public Optional<Perfil> perfilActivoPorEmail(String email) {
            return Optional.ofNullable(porEmail.get(email)).filter(u -> u.activo).map(Usuario::perfil);
        }

        @Override
        public void marcarEmailVerificado(UUID usuarioId) {
            porId(usuarioId).verificado = true;
        }

        @Override
        public void cambiarContrasenia(UUID usuarioId, String hashContrasenia) {
            Usuario u = porId(usuarioId);
            u.hash = hashContrasenia;
            u.fallos = 0;
            u.bloqueadoHasta = null;
        }

        Usuario porId(UUID id) {
            return porEmail.values().stream().filter(u -> u.id.equals(id)).findFirst().orElseThrow();
        }
    }

    static final class SesionesEnMemoria implements SesionRepository {

        /** Hash del token -> usuario. */
        final Map<ByteBuffer, UUID> vigentes = new HashMap<>();

        @Override
        public void crear(UUID usuarioId, byte[] hashToken, Instant expira) {
            vigentes.put(ByteBuffer.wrap(hashToken), usuarioId);
        }

        @Override
        public Optional<SesionPanel> buscarVigente(byte[] hashToken, Instant ahora) {
            return Optional.empty();
        }

        @Override
        public void revocar(byte[] hashToken) {
            vigentes.remove(ByteBuffer.wrap(hashToken));
        }

        @Override
        public void revocarTodas(UUID usuarioId) {
            vigentes.values().removeIf(usuarioId::equals);
        }
    }

    static final class TokensEnMemoria implements TokenEmailRepository {

        record Token(UUID usuarioId, Proposito proposito, Instant expira) {
        }

        final Map<ByteBuffer, Token> tokens = new HashMap<>();

        @Override
        public void crear(UUID usuarioId, Proposito proposito, byte[] hashToken, Instant expira) {
            tokens.values().removeIf(t -> t.usuarioId().equals(usuarioId) && t.proposito() == proposito);
            tokens.put(ByteBuffer.wrap(hashToken), new Token(usuarioId, proposito, expira));
        }

        @Override
        public Optional<UUID> consumir(Proposito proposito, byte[] hashToken, Instant ahora) {
            Token token = tokens.get(ByteBuffer.wrap(hashToken));
            if (token == null || token.proposito() != proposito || !token.expira().isAfter(ahora)) {
                return Optional.empty();
            }
            tokens.remove(ByteBuffer.wrap(hashToken));
            return Optional.of(token.usuarioId());
        }
    }

    static final class BandejaEnMemoria implements BandejaEmailPort {

        private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

        final List<Email> enviados = new ArrayList<>();

        @Override
        public void encolar(Email email) {
            enviados.add(email);
        }

        Email ultimo() {
            return enviados.get(enviados.size() - 1);
        }

        /** El token del enlace del último email, como lo vería la persona. */
        String tokenDelUltimo() {
            Matcher m = TOKEN.matcher(ultimo().texto());
            if (!m.find()) {
                throw new AssertionError("El último email no tiene enlace con token");
            }
            return m.group(1);
        }
    }

    static final class AdminsEnMemoria implements AdminRepository {

        static final class Admin {
            final UUID id = UUID.randomUUID();
            final String email;
            final String nombre;
            final String hash;
            boolean activo = true;
            int fallos;
            Instant bloqueadoHasta;

            Admin(String email, String nombre, String hash) {
                this.email = email;
                this.nombre = nombre;
                this.hash = hash;
            }
        }

        final Map<String, Admin> porEmail = new HashMap<>();
        final Map<ByteBuffer, UUID> sesiones = new HashMap<>();

        @Override
        public Optional<UsuarioParaIngreso> buscarParaIngreso(String email) {
            return Optional.ofNullable(porEmail.get(email))
                    .map(a -> new UsuarioParaIngreso(a.id, a.hash, a.activo, a.bloqueadoHasta));
        }

        @Override
        public void registrarFallo(UUID adminId, int maximoFallos, Instant bloquearHasta) {
            Admin a = porId(adminId);
            if (a.fallos + 1 >= maximoFallos) {
                a.fallos = 0;
                a.bloqueadoHasta = bloquearHasta;
            } else {
                a.fallos++;
            }
        }

        @Override
        public void registrarIngreso(UUID adminId) {
            porId(adminId).fallos = 0;
        }

        @Override
        public Optional<PerfilAdmin> perfil(UUID adminId) {
            Admin a = porId(adminId);
            return Optional.of(new PerfilAdmin(a.id, a.nombre, a.email));
        }

        @Override
        public boolean crearSiNoExiste(String email, String nombre, String hashContrasenia) {
            return porEmail.putIfAbsent(email, new Admin(email, nombre, hashContrasenia)) == null;
        }

        @Override
        public void crearSesion(UUID adminId, byte[] hashToken, Instant expira) {
            sesiones.put(ByteBuffer.wrap(hashToken), adminId);
        }

        @Override
        public Optional<SesionAdmin> buscarSesionVigente(byte[] hashToken, Instant ahora) {
            return Optional.ofNullable(sesiones.get(ByteBuffer.wrap(hashToken))).map(SesionAdmin::new);
        }

        @Override
        public void revocarSesion(byte[] hashToken) {
            sesiones.remove(ByteBuffer.wrap(hashToken));
        }

        Admin porId(UUID id) {
            return porEmail.values().stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
        }
    }

    static final class PlataformaEnMemoria implements PlataformaRepository {

        record Accion(UUID admin, String accion, UUID empresa, String detalle) {
        }

        final Map<UUID, EstadoEmpresa> empresas = new HashMap<>();
        final List<Accion> acciones = new ArrayList<>();
        String ultimaBusqueda;
        Instant ultimoDesde;

        UUID agregarEmpresa() {
            UUID id = UUID.randomUUID();
            empresas.put(id, EstadoEmpresa.ACTIVA);
            return id;
        }

        @Override
        public ResumenPlataforma resumen(Instant desde) {
            ultimoDesde = desde;
            long activas = empresas.values().stream().filter(e -> e == EstadoEmpresa.ACTIVA).count();
            return new ResumenPlataforma(empresas.size(), activas, empresas.size() - activas, 0);
        }

        @Override
        public List<EmpresaAdmin> empresas(String busqueda, Instant desde, int limite) {
            ultimaBusqueda = busqueda;
            ultimoDesde = desde;
            return empresas.keySet().stream().map(id -> empresa(id, desde).orElseThrow()).limit(limite).toList();
        }

        @Override
        public Optional<EmpresaAdmin> empresa(UUID empresaId, Instant desde) {
            EstadoEmpresa estado = empresas.get(empresaId);
            return estado == null
                    ? Optional.empty()
                    : Optional.of(new EmpresaAdmin(empresaId, "Empresa", "e@e.test", estado, Instant.EPOCH, "Ana",
                            "ana@e.test", true, null, 0, 0, 0));
        }

        @Override
        public boolean cambiarEstado(UUID empresaId, EstadoEmpresa actual, EstadoEmpresa nuevo) {
            if (empresas.get(empresaId) != actual) {
                return false;
            }
            empresas.put(empresaId, nuevo);
            return true;
        }

        @Override
        public void registrarAccion(UUID adminId, String accion, UUID empresaId, String detalle) {
            acciones.add(new Accion(adminId, accion, empresaId, detalle));
        }

        @Override
        public List<AccionAdmin> acciones(int limite) {
            return List.of();
        }
    }

    static final class RelojMovil extends Clock {

        private Instant ahora;

        RelojMovil(Instant inicio) {
            this.ahora = inicio;
        }

        void avanzar(Duration duracion) {
            ahora = ahora.plus(duracion);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }
}
