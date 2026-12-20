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
    if (!/^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(email)) {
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
        html: `<div style="margin:0;padding:24px;background:#FAF7F8;font-family:Arial,sans-serif;color:#49313E;line-height:1.6">
          <div style="max-width:560px;margin:0 auto;background:#FFFFFF;border-radius:16px;padding:28px">
            <h2 style="margin:0 0 20px;color:#A85F76">Um lar mais organizado começa aqui.</h2>
            <p>Olá!</p>
            <p>Você recebeu este convite para conhecer o Nossa Casa, um aplicativo criado para ajudar a organizar a rotina doméstica.</p>
            <p>Com ele, você pode organizar tarefas, compras, compromissos e despesas em um só lugar.</p>
            <div style="background-color:#F1DDE2;border-radius:12px;padding:18px 12px;text-align:center;margin:22px 0">
              <a href="${downloadUrl}" style="display:inline-block;background:#B96F83;color:#FFFFFF;text-decoration:none;font-weight:bold;padding:13px 24px;border-radius:10px">Conhecer e baixar o Nossa Casa</a>
            </div>
            <p style="font-size:12px;color:#766873">Este convite é apenas para conhecer o aplicativo. Ele não concede acesso à residência de quem enviou o e-mail.</p>
          </div>
        </div>`,
      }),
    });
    if (!response.ok) return Response.json({ error: "email_delivery_failed", detail: (await response.text()).slice(0, 300) }, { status: 502, headers: cors });
    return Response.json({ success: true, message: "Pronto, seu convite foi enviado!" }, { headers: cors });
  } catch (error) {
    return Response.json({ error: error instanceof Error ? error.message : "unexpected_error" }, { status: 500, headers: cors });
  }
});
