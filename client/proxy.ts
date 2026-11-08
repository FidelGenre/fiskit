import { NextResponse, type NextRequest } from "next/server";
import { COOKIE_SESION, COOKIE_SESION_ADMIN } from "@/lib/session-cookie";

/**
 * Chequeo optimista: sin la cookie de sesión, el dashboard (o el panel /admin) redirige a su login
 * sin llegar a renderizar. La validación real la hace el backend en cada petición; si la cookie
 * venció o es falsa, las páginas redirigen al login al recibir 401.
 *
 * Optimistic check: without the session cookie, the dashboard (or /admin) redirects to its login
 * before rendering. The real validation happens in the backend on every request.
 */
export function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;

  if (pathname === "/admin" || pathname.startsWith("/admin/")) {
    if (pathname === "/admin/login" || request.cookies.has(COOKIE_SESION_ADMIN)) {
      return NextResponse.next();
    }
    return NextResponse.redirect(new URL("/admin/login", request.url));
  }

  if (request.cookies.has(COOKIE_SESION)) {
    return NextResponse.next();
  }
  const login = new URL("/login", request.url);
  login.searchParams.set("next", pathname);
  return NextResponse.redirect(login);
}

export const config = {
  matcher: ["/dashboard", "/dashboard/:path*", "/admin", "/admin/:path*"],
};
