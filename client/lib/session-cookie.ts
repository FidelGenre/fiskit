/**
 * Nombres de las cookies de sesión. Están aparte de session.ts porque proxy.ts también los usa.
 * Session cookie names. Kept apart from session.ts because proxy.ts uses them too.
 */
export const COOKIE_SESION = "session";

/**
 * Sesión del panel de admin de la plataforma: otra cookie y otro token, así una sesión de empresa
 * nunca sirve en /admin ni al revés.
 *
 * Platform admin session: a separate cookie and token, so a company session never works in /admin.
 */
export const COOKIE_SESION_ADMIN = "admin_session";
