/**
 * Salud del dashboard para el balanceador: responde 200 si el servidor de Next está vivo. No
 * consulta el backend a propósito: si el backend cae, reiniciar el dashboard no ayuda.
 *
 * Dashboard health check for the load balancer. It deliberately does not call the backend.
 */
export function GET() {
  return Response.json({ status: "UP" }, { headers: { "cache-control": "no-store" } });
}
