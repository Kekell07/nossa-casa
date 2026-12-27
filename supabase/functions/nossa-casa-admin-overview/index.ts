import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  try {
    const url = Deno.env.get("SUPABASE_URL") || "";
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") || "";
    const secretKeys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}");
    const serviceKey = secretKeys.default || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
    if (!url || !anonKey || !serviceKey) return json({ error: "server_not_configured" }, 503);

    const authorization = req.headers.get("Authorization") || "";
    const jwt = authorization.replace(/^Bearer\\s+/i, "");
    if (!jwt || jwt === authorization) return json({ error: "authentication_required" }, 401);

    const authClient = createClient(url, anonKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: authData, error: authError } = await authClient.auth.getUser(jwt);
    if (authError || !authData.user) return json({ error: "invalid_session" }, 401);

    const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: allowed, error: roleError } = await admin.rpc("is_platform_admin", { p_user_id: authData.user.id });
    if (roleError) {
      console.error("Admin role check failed", roleError.code || "role_check_error");
      return json({ error: "admin_authorization_unavailable" }, 503);
    }
    if (allowed !== true) return json({ error: "admin_access_required" }, 403);

    const now = new Date();
    const monthStart = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), 1)).toISOString();
    const count = async (query: PromiseLike<{ count: number | null; error: { message: string } | null }>) => {
      const result = await query;
      if (result.error) throw new Error("dashboard_query_failed");
      return result.count ?? 0;
    };

    const [
      totalUsers, newUsers, totalHouseholds, activeSubscriptions,
      gracePeriodSubscriptions, onHoldSubscriptions, canceledSubscriptions,
      expiredSubscriptions, verifiedTransactions
    ] = await Promise.all([
      count(admin.from("profiles").select("user_id", { count: "exact", head: true })),
      count(admin.from("profiles").select("user_id", { count: "exact", head: true }).gte("created_at", monthStart)),
      count(admin.from("households").select("id", { count: "exact", head: true })),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("subscription_status", "active")),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("subscription_status", "grace_period")),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("subscription_status", "on_hold")),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("subscription_status", "canceled")),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("subscription_status", "expired")),
      count(admin.from("store_transactions").select("id", { count: "exact", head: true }).eq("status", "verified")),
    ]);

    const accessedAt = new Date().toISOString();
    await admin.from("platform_admins").update({ last_access_at: accessedAt, updated_at: accessedAt })
      .eq("user_id", authData.user.id);
    await admin.from("platform_admin_audit_log").insert({
      actor_user_id: authData.user.id,
      action: "admin.dashboard.viewed",
      resource_type: "dashboard",
      metadata: { source: "admin-overview" },
    }).schema("private");

    return json({
      generated_at: accessedAt,
      currency: "BRL",
      users: { total: totalUsers, new_this_month: newUsers },
      households: { total: totalHouseholds },
      subscriptions: {
        active: activeSubscriptions,
        grace_period: gracePeriodSubscriptions,
        on_hold: onHoldSubscriptions,
        canceled: canceledSubscriptions,
        expired: expiredSubscriptions,
      },
      transactions: { verified: verifiedTransactions },
      financials: {
        revenue_gross_minor: null,
        store_fees_minor: null,
        revenue_net_minor: null,
        note: "Valores financeiros aguardam conciliação com relatórios oficiais da Google Play.",
      },
    });
  } catch (error) {
    console.error("Admin overview failed", error instanceof Error ? error.message : "unknown_error");
    return json({ error: "admin_dashboard_unavailable" }, 500);
  }
});