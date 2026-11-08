/**
 * Dashboard health check for the load balancer: returns 200 if the Next server is alive. It
 * deliberately does not call the backend: if the backend is down, restarting the dashboard does not help.
 */
export function GET() {
  return Response.json({ status: "UP" }, { headers: { "cache-control": "no-store" } });
}
