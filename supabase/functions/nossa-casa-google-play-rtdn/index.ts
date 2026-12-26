import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

let cachedKeys: { keys: JsonWebKey[]; expiresAt: number } | null = null;
type Claims = { iss?: string; aud?: string | string[]; exp?: number; iat?: number; email?: string; email_verified?: boolean };

function decodeBase64Url(value: string): Uint8Array {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(normalized + "=".repeat((4 - normalized.length % 4) % 4));
  return Uint8Array.from(binary, c => c.charCodeAt(0));
}
function decodeJsonPart<T>(value: string): T {
  return JSON.parse(new TextDecoder().decode(decodeBase64Url(value))) as T;
}
async function googleSigningKeys(): Promise<JsonWebKey[]> {
  if (cachedKeys && cachedKeys.expiresAt > Date.now()) return cachedKeys.keys;
  const response = await fetch("https://www.googleapis.com/oauth2/v3/certs");
  if (!response.ok) throw new Error("google_signing_keys_unavailable");
  const body = await response.json();
  const cache = response.headers.get("cache-control") || "";
  const maxAge = Number(cache.match(/max-age=(\d+)/)?.[1] || 300);
  cachedKeys = { keys: body.keys || [], expiresAt: Date.now() + Math.max(60, Math.min(maxAge, 3600)) * 1000 };
  return cachedKeys.keys;
}
async function verifyPubSubJwt(request: Request): Promise<Claims> {
  const auth = request.headers.get("Authorization") || "";
  const match = auth.match(/^Bearer\s+(.+)$/i);
  if (!match) throw new Error("pubsub_auth_missing");
  const parts = match[1].split(".");
  if (parts.length !== 3) throw new Error("pubsub_jwt_invalid");
  const header = decodeJsonPart<{ alg?: string; kid?: string }>(parts[0]);
  const claims = decodeJsonPart<Claims>(parts[1]);
  if (header.alg !== "RS256" || !header.kid) throw new Error("pubsub_jwt_algorithm_invalid");
  const keys = await googleSigningKeys();
  const jwk = keys.find(key => (key as JsonWebKey & { kid?: string }).kid === header.kid);
  if (!jwk) throw new Error("pubsub_jwt_key_unknown");
  const publicKey = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", publicKey, decodeBase64Url(parts[2]), new TextEncoder().encode(parts[0] + "." + parts[1]));
  if (!valid) throw new Error("pubsub_jwt_signature_invalid");

  const expectedAudience = Deno.env.get("GOOGLE_PUBSUB_AUDIENCE") || "";
  const expectedEmail = Deno.env.get("GOOGLE_PUBSUB_SERVICE_ACCOUNT_EMAIL") || "";
  const audienceOk = Array.isArray(claims.aud) ? claims.aud.includes(expectedAudience) : claims.aud === expectedAudience;
  const now = Math.floor(Date.now() / 1000);
  if (!expectedAudience || !expectedEmail) throw new Error("pubsub_auth_not_configured");
  if (claims.iss !== "https://accounts.google.com" && claims.iss !== "accounts.google.com") throw new Error("pubsub_jwt_issuer_invalid");
  if (!audienceOk || claims.email !== expectedEmail || claims.email_verified !== true) throw new Error("pubsub_jwt_claims_invalid");
  if (!claims.exp || claims.exp <= now || !claims.iat || claims.iat > now + 300) throw new Error("pubsub_jwt_time_invalid");
  return claims;
}
async function googleAccessToken(account: Record<string, string>): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const encode = (value: unknown) => {
    const bytes = new TextEncoder().encode(JSON.stringify(value));
    let binary = ""; for (const b of bytes) binary += String.fromCharCode(b);
    return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
  };
  const unsigned = encode({ alg: "RS256", typ: "JWT" }) + "." + encode({
    iss: account.client_email, scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: account.token_uri || "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  });
  const pem = account.private_key.replace(/\\n/g, "\n");
  const der = Uint8Array.from(atob(pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "")), c => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const signature = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
  const assertion = unsigned + "." + (() => { let b=""; for(const v of signature)b+=String.fromCharCode(v); return btoa(b).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/g,""); })();
  const response = await fetch(account.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok || !body.access_token) throw new Error("google_authorization_failed");
  return String(body.access_token);
}
function subscriptionState(value: string): string {
  const map: Record<string, string> = {
    SUBSCRIPTION_STATE_PENDING: "pending", SUBSCRIPTION_STATE_ACTIVE: "active",
    SUBSCRIPTION_STATE_IN_GRACE_PERIOD: "grace_period", SUBSCRIPTION_STATE_ON_HOLD: "on_hold",
    SUBSCRIPTION_STATE_PAUSED: "paused", SUBSCRIPTION_STATE_CANCELED: "canceled",
    SUBSCRIPTION_STATE_EXPIRED: "expired", SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED: "revoked",
  };
  return map[value] || "unknown";
}
function notificationType(data: any): string {
  if (data.testNotification) return "TEST";
  if (data.subscriptionNotification) return "SUBSCRIPTION_" + String(data.subscriptionNotification.notificationType ?? "UNKNOWN");
  if (data.voidedPurchaseNotification) return "VOIDED_PURCHASE";
  if (data.oneTimeProductNotification) return "ONE_TIME_PRODUCT";
  return "UNKNOWN";
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  let admin: ReturnType<typeof createClient> | null = null;
  let providerEventId = "";
  try {
    await verifyPubSubJwt(req);
    const url = Deno.env.get("SUPABASE_URL") || "";
    const secretKeys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}");
    const serviceKey = secretKeys.default || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
    const accountRaw = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON") || "";
    const packageName = Deno.env.get("GOOGLE_PLAY_PACKAGE_NAME") || "br.com.nossacasa";
    if (!url || !serviceKey || !accountRaw) return json({ error: "server_not_configured" }, 503);
    admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });

    const envelope = await req.json();
    const message = envelope?.message;
    providerEventId = String(message?.messageId || "");
    if (!providerEventId || providerEventId.length > 256 || !message?.data) return json({ error: "invalid_pubsub_envelope" }, 400);
    const decoded = new TextDecoder().decode(decodeBase64Url(String(message.data)));
    const notification = JSON.parse(decoded);
    const eventType = notificationType(notification);
    if (notification.packageName !== packageName) return json({ error: "package_name_mismatch" }, 400);

    const { data: shouldProcess, error: claimError } = await admin.rpc("claim_google_play_rtdn_event", {
      p_event_id: providerEventId, p_event_type: eventType,
    });
    if (claimError) throw new Error("event_claim_failed");
    if (!shouldProcess) return new Response(null, { status: 204 });

    if (notification.testNotification) {
      await admin.from("provider_events").update({ processing_status: "processed", processed_at: new Date().toISOString(), last_error_code: null })
        .eq("store", "google_play").eq("provider_event_id", providerEventId);
      return new Response(null, { status: 204 });
    }

    const subNotification = notification.subscriptionNotification;
    const voided = notification.voidedPurchaseNotification;
    const purchaseToken = String(subNotification?.purchaseToken || voided?.purchaseToken || "");
    if (!purchaseToken) {
      await admin.from("provider_events").update({ processing_status: "processed", processed_at: new Date().toISOString() })
        .eq("store", "google_play").eq("provider_event_id", providerEventId);
      return new Response(null, { status: 204 });
    }

    const account = JSON.parse(accountRaw);
    const googleToken = await googleAccessToken(account);
    const lookupUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
      encodeURIComponent(packageName) + "/purchases/subscriptionsv2/tokens/" + encodeURIComponent(purchaseToken);
    const lookup = await fetch(lookupUrl, { headers: { Authorization: "Bearer " + googleToken, Accept: "application/json" } });
    const purchase = await lookup.json().catch(() => ({}));
    if (!lookup.ok) {
      console.error("RTDN subscriptionsv2 lookup failed", lookup.status);
      throw new Error("google_subscription_lookup_failed");
    }
    const items = Array.isArray(purchase.lineItems) ? purchase.lineItems : [];
    if (items.length !== 1) throw new Error("unsupported_subscription_line_items");
    const item = items[0];
    const googleProductId = String(item.productId || "");
    const basePlanId = String(item.offerDetails?.basePlanId || "");
    const expiresAt = String(item.expiryTime || "");
    if (!googleProductId || !basePlanId || !expiresAt || Number.isNaN(Date.parse(expiresAt))) throw new Error("invalid_subscription_resource");

    const { data: transaction } = await admin.from("store_transactions")
      .select("id,user_id,household_id,product_id")
      .eq("store", "google_play").eq("purchase_token", purchaseToken).maybeSingle();
    let owner = transaction;
    if (!owner && purchase.linkedPurchaseToken) {
      const { data: linked } = await admin.from("store_transactions")
        .select("id,user_id,household_id,product_id")
        .eq("store", "google_play").eq("purchase_token", String(purchase.linkedPurchaseToken)).maybeSingle();
      owner = linked;
    }
    if (!owner) throw new Error("purchase_token_not_registered_yet");

    const { data: product, error: productError } = await admin.from("store_products")
      .select("id").eq("store", "google_play").eq("google_product_id", googleProductId)
      .eq("base_plan_id", basePlanId).eq("active", true).eq("recurring", true)
      .eq("purchase_type", "subscription").maybeSingle();
    if (productError || !product) throw new Error("subscription_product_not_found");

    const { error: applyError } = await admin.rpc("apply_google_play_subscription", {
      p_user_id: owner.user_id, p_household_id: owner.household_id, p_product_id: product.id,
      p_purchase_token: purchaseToken, p_order_id: String(item.latestSuccessfulOrderId || purchase.latestOrderId || ""),
      p_subscription_status: subscriptionState(String(purchase.subscriptionState || "")),
      p_expires_at: expiresAt, p_auto_renewing: Boolean(item.autoRenewingPlan?.autoRenewEnabled),
      p_linked_purchase_token: String(purchase.linkedPurchaseToken || ""),
      p_acknowledgement_state: String(purchase.acknowledgementState || "ACKNOWLEDGEMENT_STATE_UNSPECIFIED"),
    });
    if (applyError) throw new Error("subscription_state_update_failed");

    await admin.from("provider_events").update({ processing_status: "processed", processed_at: new Date().toISOString(), last_error_code: null })
      .eq("store", "google_play").eq("provider_event_id", providerEventId);
    return new Response(null, { status: 204 });
  } catch (error) {
    const code = error instanceof Error ? error.message : "unknown_error";
    console.error("Google Play RTDN processing failed", code);
    if (admin && providerEventId) {
      await admin.from("provider_events").update({ processing_status: "retry", last_error_code: code.slice(0, 120) })
        .eq("store", "google_play").eq("provider_event_id", providerEventId);
    }
    return json({ error: "rtdn_processing_failed" }, 500);
  }
});