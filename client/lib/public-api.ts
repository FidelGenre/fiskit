/**
 * Public address of the backend API, for the docs links and examples. Set NEXT_PUBLIC_API_URL in
 * production (for example https://api.fiskit.com.ar); it is read at build time.
 */
export const PUBLIC_API_URL = (process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080").replace(/\/$/, "");
export const API_DOCS_URL = `${PUBLIC_API_URL}/swagger-ui.html`;

/** Public address of this website, for the sitemap and robots.txt. */
export const SITE_URL = (process.env.NEXT_PUBLIC_SITE_URL ?? "https://fiskit.com.ar").replace(/\/$/, "");

/** Where customers write to: support, sales and replies to our emails. */
export const CONTACT_EMAIL = process.env.NEXT_PUBLIC_CONTACT_EMAIL ?? "fiskitcontact@gmail.com";
