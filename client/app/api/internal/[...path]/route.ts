import type { NextRequest } from "next/server";
import { backendFetch } from "@/lib/backend";
import { requestMessages } from "@/lib/i18n/request";

/**
 * Proxy from client components to the internal API. It only forwards the routes the dashboard uses,
 * and adds the internal token and the cookie's session on the server side.
 */
const ALLOWED = [
  /^api-keys$/,
  /^api-keys\/[0-9a-f-]{36}\/revoke$/,
  /^credentials$/,
  /^account$/,
  /^account\/password$/,
  /^dashboard\/(summary|events)$/,
  /^authority\/settings$/,
  /^authority\/settings\/(test|live)$/,
  /^authority\/(certificate-requests|connection-test|delegation)$/,
  /^billing$/,
  /^billing\/plan$/,
  /^billing\/overage$/,
  /^documents\/issuer-profile$/,
  /^documents\/notifications$/,
  /^documents\/export$/,
  /^documents\/taxpayers\/\d{11}$/,
  /^integrations\/mercadopago$/,
  /^integrations\/mercadopago\/(authorize|connect|settings|disconnect)$/,
  /^integrations\/tiendanube$/,
  /^integrations\/tiendanube\/(authorize|connect|settings|disconnect)$/,
  /^webhooks$/,
  /^webhooks\/(test|live)$/,
  /^webhooks\/(test|live)\/(test|rotate-secret|delete)$/,
  /^documents\/invoices\/[0-9a-f-]{36}\/(pdf|email)$/,
  /^dashboard\/invoices$/,
  /^dashboard\/customers$/,
  /^dashboard\/customers\/(cuit|cuil|dni)\/\d{7,11}$/,
  /^dashboard\/invoices\/[0-9a-f-]{36}\/(collection|paid|remind|notes)$/,
];

async function forward(request: NextRequest, ctx: RouteContext<"/api/internal/[...path]">) {
  const t = await requestMessages();
  // CSRF defense on top of SameSite=Lax: writes are accepted only from this same site
  if (request.method !== "GET" && !sameOrigin(request)) {
    return Response.json(
      { error: { type: "authentication_error", code: "origin_invalid", message: t.common.originNotAllowed } },
      { status: 403 },
    );
  }

  const path = (await ctx.params).path.join("/");
  if (!ALLOWED.some((pattern) => pattern.test(path))) {
    return Response.json({ error: { type: "invalid_request_error", code: "resource_missing", message: t.common.routeNotFound } }, { status: 404 });
  }

  const headers = new Headers();
  const contentType = request.headers.get("content-type");
  if (contentType) headers.set("content-type", contentType);
  // Issuing from the dashboard: a retry of the same form never issues a second invoice
  const idempotencyKey = request.headers.get("idempotency-key");
  if (idempotencyKey) headers.set("idempotency-key", idempotencyKey);
  const body = request.method === "GET" ? undefined : await request.arrayBuffer();

  try {
    const response = await backendFetch(path + request.nextUrl.search, { method: request.method, headers, body: body });
    return new Response(response.body, {
      status: response.status,
      headers: passthroughHeaders(response),
    });
  } catch {
    return Response.json(
      { error: { type: "api_error", code: "backend_unreachable", message: t.common.backendUnreachable } },
      { status: 502 },
    );
  }
}

export const GET = forward;
export const POST = forward;
export const PUT = forward;

function sameOrigin(request: NextRequest) {
  const origin = request.headers.get("origin");
  if (!origin) return false;
  try {
    return new URL(origin).host === request.headers.get("host");
  } catch {
    return false;
  }
}

/** The content type, plus the file name and caching of downloads such as a voucher PDF. */
function passthroughHeaders(response: Response) {
  const headers = new Headers({ "content-type": response.headers.get("content-type") ?? "application/json" });
  for (const name of ["content-disposition", "cache-control"]) {
    const value = response.headers.get(name);
    if (value) headers.set(name, value);
  }
  return headers;
}
