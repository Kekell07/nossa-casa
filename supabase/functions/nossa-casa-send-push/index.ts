import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json",
};

function b64url(input: Uint8Array | string): string {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function pemToBytes(pem: string): Uint8Array {
  const clean = pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  const binary = atob(clean);
  return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}

async function getGoogleAccessToken(serviceAccount: any): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const unsigned = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToBytes(serviceAccount.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = new Uint8Array(await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned),
  ));
  const assertion = `${unsigned}.${b64url(signature)}`;
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const payload = await response.json();
  if (!response.ok || !payload.access_token) throw new Error("google_oauth_failed");
  return payload.access_token;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "method_not_allowed" }, { status: 405, headers: cors });

  let adminClient: any = null;
  try {
    const serviceAccountRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    if (!serviceAccountRaw || !serviceRoleKey || !supabaseUrl) {
      return Response.json({ error: "server_not_configured" }, { status: 503, headers: cors });
    }

    const payload = await req.json();
    const record = payload?.record;
    if (payload?.type !== "INSERT" || payload?.table !== "notifications" ||
        !record?.id || !record?.user_id || !record?.title || !record?.body) {
      return Response.json({ error: "invalid_webhook_payload" }, { status: 400, headers: cors });
    }

    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    adminClient = admin;
    const { data: notification, error: notificationError } = await admin
      .from("notifications")
      .select("id,user_id,title,body,data,push_sent_at")
      .eq("id", record.id)
      .maybeSingle();
    if (notificationError) throw notificationError;
    if (!notification || notification.push_sent_at) {
      return Response.json({ ok: true, skipped: true }, { headers: cors });
    }

    const { data: devices, error: deviceError } = await admin
      .from("device_push_tokens")
      .select("id,token")
      .eq("user_id", notification.user_id)
      .eq("active", true);
    if (deviceError) throw deviceError;
    // Keep the notification pending. The registration flow and scheduled retry
    // will deliver it as soon as this user has an active device token.
    if (!devices?.length) {
      return Response.json({ ok: true, delivered: 0, pending: true }, { headers: cors });
    }

    const serviceAccount = JSON.parse(serviceAccountRaw);
    const projectId = serviceAccount.project_id;
    if (!projectId || !serviceAccount.client_email || !serviceAccount.private_key) {
      return Response.json({ error: "invalid_firebase_service_account" }, { status: 503, headers: cors });
    }
    const accessToken = await getGoogleAccessToken(serviceAccount);
    let delivered = 0;
    const invalidTokenIds: string[] = [];
    const failures: string[] = [];

    for (const device of devices) {
      const fcmResponse = await fetch(
        `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
        {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${accessToken}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            message: {
              token: device.token,
              notification: { title: notification.title, body: notification.body },
              data: Object.fromEntries(
                Object.entries(notification.data ?? {}).map(([key, value]) => [key, String(value)]),
              ),
              android: {
                priority: "high",
                notification: {
                  channel_id: "nossa_casa_updates",
                  sound: "default",
                  default_vibrate_timings: true,
                },
              },
            },
          }),
        },
      );
      if (fcmResponse.ok) {
        delivered++;
      } else {
        const detail = await fcmResponse.text();
        if (fcmResponse.status === 404 || detail.includes("UNREGISTERED")) {
          invalidTokenIds.push(device.id);
        } else {
          failures.push(`device_${device.id}:${fcmResponse.status}`);
          console.error("FCM delivery failed", fcmResponse.status, detail.slice(0, 500));
        }
      }
    }

    if (invalidTokenIds.length) {
      const { error } = await admin.from("device_push_tokens").update({ active: false }).in("id", invalidTokenIds);
      if (error) throw error;
    }
    if (failures.length || delivered !== devices.length) {
      console.error("FCM delivery incomplete", failures);
      await admin.from("admin_system_events").insert({
        severity: "warning",
        component: "push",
        event_name: "fcm_delivery_incomplete",
        message: "A entrega push não foi concluída para todos os dispositivos.",
        context: { delivered, failed: failures.length, total_devices: devices.length, invalid_tokens: invalidTokenIds.length },
      });
      await admin.from("admin_notification_recipients").update({ status: "failed" }).eq("notification_id", notification.id);
      return Response.json({ error: "fcm_delivery_incomplete", delivered, failed: failures.length }, { status: 502, headers: cors });
    }

    const { error: markError } = await admin.from("notifications")
      .update({ push_sent_at: new Date().toISOString() })
      .eq("id", notification.id)
      .is("push_sent_at", null);
    if (markError) throw markError;
    await admin.from("admin_notification_recipients").update({ status: "delivered" }).eq("notification_id", notification.id);
    return Response.json({ ok: true, delivered, invalid_tokens: invalidTokenIds.length }, { headers: cors });
  } catch (error) {
    console.error("push notification failed", error);
    if (adminClient) {
      await adminClient.from("admin_system_events").insert({
        severity: "error",
        component: "push",
        event_name: "push_delivery_exception",
        message: "Falha interna ao processar uma notificação push.",
        context: {},
      });
    }
    return Response.json({ error: "push_delivery_failed" }, { status: 500, headers: cors });
  }
});
