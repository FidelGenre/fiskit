package com.invoicing.application.port.out;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminProfile;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Admins de la plataforma y sus sesiones. / Platform admins and their sessions. */
public interface AdminRepository {

    /** @param email ya normalizado */
    Optional<LoginUser> findForLogin(String email);

    /** Igual que en {@link UsuarioRepository#registrarFallo}. */
    void registerFailure(UUID adminId, int maxFailures, Instant lockUntil);

    void registerLogin(UUID adminId);

    Optional<AdminProfile> profile(UUID adminId);

    /** @return true si lo creó; false si ya existía un admin con ese email (no lo modifica) */
    boolean createIfMissing(String email, String name, String passwordHash);

    /** También borra las sesiones vencidas o cerradas del mismo admin. */
    void createSession(UUID adminId, byte[] hashToken, Instant expires);

    /** @return vacío si no existe, venció, fue cerrada o el admin está deshabilitado */
    Optional<AdminSession> findValidSession(byte[] hashToken, Instant now);

    void revokeSession(byte[] hashToken);
}
