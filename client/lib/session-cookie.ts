/** Session cookie names. Kept apart from session.ts because proxy.ts uses them too. */
export const SESSION_COOKIE = "session";

/**
 * Platform admin panel session: a separate cookie and token, so a company session never works in
 * /admin and vice versa.
 */
export const ADMIN_SESSION_COOKIE = "admin_session";
