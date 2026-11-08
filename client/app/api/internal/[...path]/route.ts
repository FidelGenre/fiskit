import type { NextRequest } from "next/server";
import { backendFetch } from "@/lib/backend";

/**
 * Proxy de los componentes de cliente hacia la API interna. Solo reenvía las rutas que usa el
 * dashboard, y agrega del lado del servidor el token interno y la sesión de la cookie.
 */
const PERMITIDAS = [
  /^api-keys$/,
  /^api-keys\/[0-9a-f-]{36}\/revoke$/,
  /^credentials$/,
  /^dashboard\/(summary|events)$/,
  /^authority\/settings$/,
  /^authority\/settings\/(test|live)$/,
  /^authority\/(certificate-requests|connection-test)$/,
];

async function reenviar(request: NextRequest, ctx: RouteContext<"/api/internal/[...path]">) {
  // Defensa contra CSRF además de SameSite=Lax: una escritura solo se acepta desde este mismo sitio
  // CSRF defense on top of SameSite=Lax: writes are accepted only from this same site
  if (request.method !== "GET" && !mismoOrigen(request)) {
    return Response.json(
      { error: { type: "authentication_error", code: "origin_invalid", message: "Origen no permitido" } },
      { status: 403 },
    );
  }

  const ruta = (await ctx.params).path.join("/");
  if (!PERMITIDAS.some((patron) => patron.test(ruta))) {
    return Response.json({ error: { type: "invalid_request_error", code: "resource_missing", message: "Ruta inexistente" } }, { status: 404 });
  }

  const headers = new Headers();
  const tipo = request.headers.get("content-type");
  if (tipo) headers.set("content-type", tipo);
  const cuerpo = request.method === "GET" ? undefined : await request.arrayBuffer();

  try {
    const respuesta = await backendFetch(ruta + request.nextUrl.search, { method: request.method, headers, body: cuerpo });
    return new Response(respuesta.body, {
      status: respuesta.status,
      headers: { "content-type": respuesta.headers.get("content-type") ?? "application/json" },
    });
  } catch {
    return Response.json(
      { error: { type: "api_error", code: "backend_unreachable", message: "No se pudo conectar con la API" } },
      { status: 502 },
    );
  }
}

export const GET = reenviar;
export const POST = reenviar;
export const PUT = reenviar;

function mismoOrigen(request: NextRequest) {
  const origen = request.headers.get("origin");
  if (!origen) return false;
  try {
    return new URL(origen).host === request.headers.get("host");
  } catch {
    return false;
  }
}
