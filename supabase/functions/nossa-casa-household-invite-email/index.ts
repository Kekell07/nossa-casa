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
  if (!authHeader.startsWith("Bearer ")) {
    return Response.json({ error: "authentication_required" }, { status: 401, headers: cors });
  }

  const url = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const userClient = createClient(url, anonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const adminClient = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    const { data: userData, error: userError } = await userClient.auth.getUser();
    if (userError || !userData.user) {
      return Response.json({ error: "invalid_session" }, { status: 401, headers: cors });
    }

    const body = await req.json();
    const householdId = String(body.household_id ?? "");
    const email = String(body.email ?? "").trim().toLowerCase();
    if (!householdId || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      return Response.json({ error: "valid_household_and_email_required" }, { status: 400, headers: cors });
    }

    const { data: created, error: createError } = await userClient.rpc("create_household_invite", {
      target_household: householdId,
      invite_kind: "email",
      target_email: email,
    });
    if (createError) {
      return Response.json({ error: createError.message }, { status: 400, headers: cors });
    }
    const invite = Array.isArray(created) ? created[0] : created;
    if (!invite?.invite_token || !invite?.invite_id) {
      return Response.json({ error: "invite_creation_failed" }, { status: 500, headers: cors });
    }

    const redirectTo = `nossacasa://auth-callback?invite_token=${encodeURIComponent(invite.invite_token)}`;
    let deliveryError: string | null = null;
    const { error: adminInviteError } = await adminClient.auth.admin.inviteUserByEmail(email, {
      redirectTo,
      data: { household_invite: true },
    });

    if (adminInviteError) {
      // Existing accounts cannot receive a second account invitation. Send a sign-in
      // magic link instead, preserving the same one-time household invitation token.
      const otpResponse = await fetch(`${url}/auth/v1/otp`, {
        method: "POST",
        headers: {
          apikey: anonKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          email,
          create_user: false,
          email_redirect_to: redirectTo,
        }),
      });
      if (!otpResponse.ok) {
        deliveryError = await otpResponse.text();
      }
    }

    if (deliveryError) {
      await userClient.rpc("revoke_household_invite", { invite_id: invite.invite_id });
      return Response.json({ error: "email_delivery_failed", detail: deliveryError.slice(0, 300) }, { status: 502, headers: cors });
    }

    return Response.json({
      success: true,
      invite_id: invite.invite_id,
      expires_at: invite.expires_at,
      message: "Convite enviado por e-mail.",
    }, { headers: cors });
  } catch (error) {
    return Response.json({ error: error instanceof Error ? error.message : "unexpected_error" }, { status: 500, headers: cors });
  }
});
