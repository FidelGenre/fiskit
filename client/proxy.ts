import { NextResponse, type NextRequest } from "next/server";
import { SESSION_COOKIE, ADMIN_SESSION_COOKIE } from "@/lib/session-cookie";

/**
 * Optimistic check: without the session cookie, the dashboard (or the /admin panel) redirects to its
 * login before rendering. The real validation happens in the backend on every request; if the cookie
 * expired or is fake, pages redirect to login on a 401.
 */
export function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;

  if (pathname === "/admin" || pathname.startsWith("/admin/")) {
    if (pathname === "/admin/login" || request.cookies.has(ADMIN_SESSION_COOKIE)) {
      return NextResponse.next();
    }
    return NextResponse.redirect(new URL("/admin/login", request.url));
  }

  if (request.cookies.has(SESSION_COOKIE)) {
    return NextResponse.next();
  }
  const login = new URL("/login", request.url);
  login.searchParams.set("next", pathname);
  return NextResponse.redirect(login);
}

export const config = {
  matcher: ["/dashboard", "/dashboard/:path*", "/admin", "/admin/:path*"],
};
