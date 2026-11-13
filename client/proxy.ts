import { NextResponse, type NextRequest } from "next/server";
import { SESSION_COOKIE, ADMIN_SESSION_COOKIE, SIGNED_IN_COOKIE } from "@/lib/session-cookie";
import { chosenLocale, LOCALE_COOKIE, LOCALE_HEADER, LOCALES, type Locale } from "@/lib/i18n/locales";

/**
 * Two jobs, before rendering:
 * - Language: URLs have no language prefix (/dashboard). The page is rewritten to /es/... or /en/...
 *   by the language the person chose in the switcher (Spanish by default), so each language stays a
 *   static page.
 * - Optimistic session check: without the session cookie, the dashboard (or the /admin panel)
 *   redirects to its login. The real validation happens in the backend on every request; if the
 *   cookie expired or is fake, pages redirect to login on a 401.
 */
export function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const prefix = LOCALES.find((l) => pathname === `/${l}` || pathname.startsWith(`/${l}/`));
  const path = prefix ? pathname.slice(prefix.length + 1) || "/" : pathname;
  const locale: Locale = prefix ?? chosenLocale(request.cookies.get(LOCALE_COOKIE)?.value);

  const login = loginRedirect(request, path);
  if (login) return login;

  const headers = new Headers(request.headers);
  headers.set(LOCALE_HEADER, locale);
  let response: NextResponse;
  if (prefix) {
    response = NextResponse.next({ request: { headers } });
  } else {
    const url = request.nextUrl.clone();
    url.pathname = `/${locale}${pathname === "/" ? "" : pathname}`;
    response = NextResponse.rewrite(url, { request: { headers } });
  }
  // The same URL answers in different languages: caches must keep one copy per language
  response.headers.set("Vary", "Cookie");
  syncSignedIn(request, response);
  return response;
}

/** Sets or clears the browser-readable hint so it always matches whether there is a session cookie. */
function syncSignedIn(request: NextRequest, response: NextResponse) {
  const session = request.cookies.has(SESSION_COOKIE);
  const hint = request.cookies.has(SIGNED_IN_COOKIE);
  if (session && !hint) {
    response.cookies.set(SIGNED_IN_COOKIE, "1", { sameSite: "lax", path: "/", maxAge: 60 * 60 * 24 * 30 });
  } else if (!session && hint) {
    response.cookies.delete(SIGNED_IN_COOKIE);
  }
}

function loginRedirect(request: NextRequest, path: string) {
  if (path === "/admin" || path.startsWith("/admin/")) {
    if (path === "/admin/login" || request.cookies.has(ADMIN_SESSION_COOKIE)) return null;
    return NextResponse.redirect(new URL("/admin/login", request.url));
  }
  if (path === "/dashboard" || path.startsWith("/dashboard/")) {
    if (request.cookies.has(SESSION_COOKIE)) return null;
    const login = new URL("/login", request.url);
    // With its query: an OAuth callback carries its one-time code there, and it must survive the login
    login.searchParams.set("next", path + request.nextUrl.search);
    return NextResponse.redirect(login);
  }
  return null;
}

export const config = {
  // Every page; not the API routes, Next's own files or static files (anything with a dot)
  matcher: ["/((?!api|_next|.*\\..*).*)"],
};
