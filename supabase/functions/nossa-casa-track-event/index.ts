import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const allowed = new Set([
  "app_open","screen_view","task_completed","finance_entry_created",
  "shopping_item_added","message_sent","household_created",
  "purchase_verified","notification_opened",
]);
const json = (value: unknown, status = 200) =>
  new Response(JSON.stringify(value), { status, headers: { ...cors, "Content-Type": "application/json" } });

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  try {
    const url = Deno.env.get("SUPABASE_URL") || "";
    const anon = Deno.env.get("SUPABASE_ANON_KEY") || "";
    const secrets = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}");
    const service = secrets.default || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
    if (!url || !anon || !service) return json({ error: "server_not_configured" }, 503);
    const authorization = req.headers.get("Authorization") || "";
    const jwt = authorization.replace(/^Bearer\\s+/i, "");
    if (!jwt || jwt === authorization) return json({ error: "authentication_required" }, 401);
    const auth = createClient(url, anon, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: userData, error: authError } = await auth.auth.getUser(jwt);
    if (authError || !userData.user) return json({ error: "invalid_session" }, 401);
    const body = await req.json().catch(() => ({}));
    const eventName = String(body.event_name || "");
    if (!allowed.has(eventName)) return json({ error: "event_not_allowed" }, 400);
    const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
    const since = new Date(Date.now() - 60_000).toISOString();
    const { count, error: rateError } = await admin.from("admin_app_events")
      .select("id", { count: "exact", head: true })
      .eq("user_id", userData.user.id).gte("occurred_at", since);
    if (rateError) throw rateError;
    if ((count || 0) >= 60) return json({ error: "event_rate_limited" }, 429);
    const raw = body.metadata && typeof body.metadata === "object" ? body.metadata : {};
    const metadata: Record<string,string> = {};
    if (eventName === "screen_view" && typeof raw.screen === "string") {
      metadata.screen = raw.screen.slice(0,40).replace(/[^a-zA-Z0-9_-]/g,"");
    }
    const { error } = await admin.from("admin_app_events").insert({
      user_id: userData.user.id, event_name: eventName, metadata,
    });
    if (error) throw error;
    return json({ ok: true });
  } catch (error) {
    console.error("App event tracking failed", error instanceof Error ? error.message : "unknown_error");
    return json({ error: "event_tracking_unavailable" }, 500);
  }
});
