import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  try {
    const url = Deno.env.get("SUPABASE_URL") || "";
    const anon = Deno.env.get("SUPABASE_ANON_KEY") || "";
    const secretKeys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}");
    const service = secretKeys.default || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
    if (!url || !anon || !service) return json({ error: "server_not_configured" }, 503);
    const authorization = req.headers.get("Authorization") || "";
    const jwt = authorization.replace(/^Bearer\s+/i, "");
    if (!jwt || jwt === authorization) return json({ error: "authentication_required" }, 401);
    const auth = createClient(url, anon, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: authData, error: authError } = await auth.auth.getUser(jwt);
    if (authError || !authData.user) return json({ error: "invalid_session" }, 401);
    const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
    const body = await req.json().catch(() => ({}));
    const action = String(body.action || "list");
    if (action === "list") {
      const { data: tickets, error } = await admin.from("admin_support_tickets")
        .select("id,subject,status,priority,category,created_at,updated_at")
        .eq("user_id", authData.user.id).order("updated_at", { ascending: false }).limit(50);
      if (error) throw error;
      const ids = (tickets || []).map(x => x.id);
      const { data: messages, error: messagesError } = ids.length
        ? await admin.from("admin_support_messages").select("id,ticket_id,author_kind,message,created_at")
          .in("ticket_id", ids).order("created_at", { ascending: true })
        : { data: [], error: null };
      if (messagesError) throw messagesError;
      return json({ tickets: (tickets || []).map(t => ({ ...t, messages: (messages || []).filter(m => m.ticket_id === t.id) })) });
    }
    if (action === "create") {
      const since = new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString();
      const { count, error: limitError } = await admin.from("admin_support_tickets")
        .select("id", { count: "exact", head: true }).eq("user_id", authData.user.id).gte("created_at", since);
      if (limitError) throw limitError;
      if ((count || 0) >= 5) return json({ error: "ticket_daily_limit" }, 429);
      const subject = String(body.subject || "").trim();
      const message = String(body.message || "").trim();
      const category = String(body.category || "general");
      if (subject.length < 4 || subject.length > 180 || message.length < 1 || message.length > 8000 ||
          !["general","billing","account","bug","suggestion","other"].includes(category)) {
        return json({ error: "invalid_ticket_data" }, 400);
      }
      const { data: ticket, error: ticketError } = await admin.from("admin_support_tickets").insert({
        user_id: authData.user.id, subject, category, status: "open", priority: "normal",
      }).select("id,subject,status,priority,category,created_at").single();
      if (ticketError) throw ticketError;
      const { error: messageError } = await admin.from("admin_support_messages").insert({
        ticket_id: ticket.id, author_user_id: authData.user.id, author_kind: "user", message,
      });
      if (messageError) {
        await admin.from("admin_support_tickets").delete().eq("id", ticket.id).eq("user_id", authData.user.id);
        throw messageError;
      }
      return json({ ticket });
    }
    if (action === "reply") {
      const ticketId = String(body.ticket_id || "");
      const message = String(body.message || "").trim();
      if (!ticketId || message.length < 1 || message.length > 8000) return json({ error: "invalid_ticket_reply" }, 400);
      const { data: ticket, error: ticketError } = await admin.from("admin_support_tickets")
        .select("id,status").eq("id", ticketId).eq("user_id", authData.user.id).maybeSingle();
      if (ticketError || !ticket) return json({ error: "ticket_not_found" }, 404);
      if (ticket.status === "closed") return json({ error: "ticket_closed" }, 409);
      const since = new Date(Date.now() - 60 * 60 * 1000).toISOString();
      const { count, error: limitError } = await admin.from("admin_support_messages")
        .select("id", { count: "exact", head: true }).eq("author_user_id", authData.user.id).gte("created_at", since);
      if (limitError) throw limitError;
      if ((count || 0) >= 20) return json({ error: "ticket_reply_rate_limited" }, 429);
      const { error } = await admin.from("admin_support_messages").insert({
        ticket_id: ticketId, author_user_id: authData.user.id, author_kind: "user", message,
      });
      if (error) throw error;
      await admin.from("admin_support_tickets").update({ status: "open", updated_at: new Date().toISOString() })
        .eq("id", ticketId).eq("user_id", authData.user.id);
      return json({ ok: true });
    }
    return json({ error: "unknown_action" }, 400);
  } catch (error) {
    console.error("Support request failed", error instanceof Error ? error.message : "unknown_error");
    return json({ error: "support_unavailable" }, 500);
  }
});
