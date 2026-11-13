/** Session cookie names. Kept apart from session.ts because proxy.ts uses them too. */
export const SESSION_COOKIE = "session";

/**
 * Platform admin panel session: a separate cookie and token, so a company session never works in
 * /admin and vice versa.
 */
export const ADMIN_SESSION_COOKIE = "admin_session";

/**
 * Readable by the browser and holding nothing secret: it only says a session cookie exists, so the static
 * marketing pages can show "Go to dashboard". The proxy keeps it in step with the session cookie.
 */
export const SIGNED_IN_COOKIE = "signed_in";
