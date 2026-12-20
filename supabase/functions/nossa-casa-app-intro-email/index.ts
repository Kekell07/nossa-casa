import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "method_not_allowed" }, { status: 405, headers: cors });
  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) return Response.json({ error: "authentication_required" }, { status: 401, headers: cors });

  const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
  const client = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    const { data, error } = await client.auth.getUser();
    if (error || !data.user) return Response.json({ error: "invalid_session" }, { status: 401, headers: cors });
    const body = await req.json();
    const email = String(body.email ?? "").trim().toLowerCase();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      return Response.json({ error: "valid_email_required" }, { status: 400, headers: cors });
    }

    const apiKey = Deno.env.get("RESEND_API_KEY");
    const from = Deno.env.get("RESEND_FROM_EMAIL");
    const downloadUrl = Deno.env.get("APP_DOWNLOAD_URL");
    if (!apiKey || !from || !downloadUrl) {
      return Response.json({ error: "intro_email_provider_not_configured" }, { status: 503, headers: cors });
    }

    const response = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        from,
        to: [email],
        subject: "Conheça o Nossa Casa",
        html: `<div style="font-family:Arial,sans-serif;line-height:1.6;color:#49313e"><h2>Organize sua casa com o Nossa Casa</h2><p>Estamos compartilhando um convite para você conhecer o aplicativo Nossa Casa.</p><p>Com ele, você pode organizar tarefas, compras, compromissos e a rotina da residência.</p><p><a href="${downloadUrl}">Conhecer e baixar o Nossa Casa</a></p></div>`,
      }),
    });
    if (!response.ok) return Response.json({ error: "email_delivery_failed", detail: (await response.text()).slice(0, 300) }, { status: 502, headers: cors });
    return Response.json({ success: true, message: "Pronto, seu convite foi enviado!" }, { headers: cors });
  } catch (error) {
    return Response.json({ error: error instanceof Error ? error.message : "unexpected_error" }, { status: 500, headers: cors });
  }
});