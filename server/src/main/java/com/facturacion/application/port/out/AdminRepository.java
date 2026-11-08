package com.facturacion.application.port.out;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.PerfilAdmin;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Admins de la plataforma y sus sesiones. / Platform admins and their sessions. */
public interface AdminRepository {

    /** @param email ya normalizado */
    Optional<UsuarioParaIngreso> buscarParaIngreso(String email);

    /** Igual que en {@link UsuarioRepository#registrarFallo}. */
    void registrarFallo(UUID adminId, int maximoFallos, Instant bloquearHasta);

    void registrarIngreso(UUID adminId);

    Optional<PerfilAdmin> perfil(UUID adminId);

    /** @return true si lo creó; false si ya existía un admin con ese email (no lo modifica) */
    boolean crearSiNoExiste(String email, String nombre, String hashContrasenia);

    /** También borra las sesiones vencidas o cerradas del mismo admin. */
    void crearSesion(UUID adminId, byte[] hashToken, Instant expira);

    /** @return vacío si no existe, venció, fue cerrada o el admin está deshabilitado */
    Optional<SesionAdmin> buscarSesionVigente(byte[] hashToken, Instant ahora);

    void revocarSesion(byte[] hashToken);
}
