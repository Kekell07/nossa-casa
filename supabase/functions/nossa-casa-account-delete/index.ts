import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "method_not_allowed" }, { status: 405, headers: cors });

  const authorization = req.headers.get("Authorization") ?? "";
  if (!authorization.startsWith("Bearer ")) {
    return Response.json({ error: "authentication_required" }, { status: 401, headers: cors });
  }

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anonKey || !serviceKey) {
    return Response.json({ error: "server_not_configured" }, { status: 503, headers: cors });
  }

  const userClient = createClient(url, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const adminClient = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) {
    return Response.json({ error: "invalid_session" }, { status: 401, headers: cors });
  }

  const { error: cleanupError } = await adminClient.rpc("delete_nossa_casa_user_data", {
    p_user_id: user.id,
  });
  if (cleanupError) {
    console.error("Nossa Casa account cleanup failed", cleanupError);
    return Response.json({ error: "account_cleanup_failed", message: "Não foi possível preparar a exclusão. Nenhuma conta foi removida." }, { status: 500, headers: cors });
  }

  const { error: deleteError } = await adminClient.auth.admin.deleteUser(user.id);
  if (deleteError) {
    console.error("Supabase Auth deletion failed", deleteError);
    return Response.json({ error: "auth_account_delete_failed", message: "Os dados do Nossa Casa foram desvinculados, mas a remoção da conta de autenticação falhou. Entre em contato com o suporte." }, { status: 500, headers: cors });
  }

  return Response.json({ success: true, message: "Conta e dados pessoais do Nossa Casa excluídos." }, { headers: cors });
});
