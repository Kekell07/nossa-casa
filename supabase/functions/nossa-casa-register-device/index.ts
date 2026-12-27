import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "method_not_allowed" }, { status: 405, headers: cors });

  const authorization = req.headers.get("Authorization") ?? "";
  const jwt = authorization.replace(/^Bearer\s+/i, "");
  if (!jwt || jwt === authorization) {
    return Response.json({ error: "unauthorized" }, { status: 401, headers: cors });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: userData, error: userError } = await admin.auth.getUser(jwt);
    if (userError || !userData.user) {
      return Response.json({ error: "invalid_session" }, { status: 401, headers: cors });
    }

    const body = await req.json();
    const token = typeof body?.token === "string" ? body.token.trim() : "";
    const action = body?.action === "unregister" ? "unregister" : "register";
    if (token.length < 40 || token.length > 4096) {
      return Response.json({ error: "invalid_device_token" }, { status: 400, headers: cors });
    }

    if (action === "unregister") {
      const { error } = await admin.from("device_push_tokens").delete()
        .eq("user_id", userData.user.id).eq("token", token);
      if (error) throw error;
    } else {
      const now = new Date().toISOString();
      const { error } = await admin.from("device_push_tokens").upsert({
        user_id: userData.user.id, token, platform: "android", active: true,
        last_seen_at: now, updated_at: now,
      }, { onConflict: "token" });
      if (error) throw error;

      // Deliver notifications that were created before this device had a token.
      const { data: pending, error: pendingError } = await admin.from("notifications")
        .select("id,user_id,title,body,data")
        .eq("user_id", userData.user.id)
        .is("push_sent_at", null)
        .gte("created_at", new Date(Date.now() - 48 * 60 * 60 * 1000).toISOString())
        .order("created_at", { ascending: true })
        .limit(100);
      if (pendingError) throw pendingError;

      for (const notification of pending ?? []) {
        const response = await fetch(`${supabaseUrl}/functions/v1/nossa-casa-send-push`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "apikey": serviceRoleKey,
            "Authorization": `Bearer ${serviceRoleKey}`,
          },
          body: JSON.stringify({
            type: "INSERT",
            table: "notifications",
            schema: "public",
            record: notification,
          }),
        });
        if (!response.ok) {
          console.error("Pending push retry failed", notification.id, response.status, (await response.text()).slice(0, 300));
        }
      }
    }

    return Response.json({ ok: true }, { headers: cors });
  } catch (error) {
    console.error("device registration failed", error);
    return Response.json({ error: "device_registration_failed" }, { status: 500, headers: cors });
  }
});
