import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

function b64url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function encode(value: unknown): string {
  return b64url(new TextEncoder().encode(JSON.stringify(value)));
}
async function googleAccessToken(account: Record<string, string>): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const unsigned = encode({ alg: "RS256", typ: "JWT" }) + "." + encode({
    iss: account.client_email, scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: account.token_uri || "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  });
  const pem = account.private_key.replace(/\\n/g, "\n");
  const der = Uint8Array.from(atob(pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "")), c => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const signature = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
  const response = await fetch(account.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: unsigned + "." + b64url(signature) }),
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok || !body.access_token) throw new Error("google_authorization_failed");
  return String(body.access_token);
}
async function obfuscatedAccountId(userId: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(userId));
  return Array.from(new Uint8Array(digest)).map(v => v.toString(16).padStart(2, "0")).join("");
}
function mapSubscriptionState(state: string): string {
  const states: Record<string, string> = {
    SUBSCRIPTION_STATE_PENDING: "pending", SUBSCRIPTION_STATE_ACTIVE: "active",
    SUBSCRIPTION_STATE_IN_GRACE_PERIOD: "grace_period", SUBSCRIPTION_STATE_ON_HOLD: "on_hold",
    SUBSCRIPTION_STATE_PAUSED: "paused", SUBSCRIPTION_STATE_CANCELED: "canceled",
    SUBSCRIPTION_STATE_EXPIRED: "expired", SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED: "revoked",
  };
  return states[state] || "unknown";
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  try {
    const url = Deno.env.get("SUPABASE_URL") || "";
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") || "";
    const secretKeys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}");
    const serviceKey = secretKeys.default || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
    const packageName = Deno.env.get("GOOGLE_PLAY_PACKAGE_NAME") || "br.com.nossacasa";
    const accountRaw = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON") || "";
    if (!url || !anonKey || !serviceKey || !accountRaw) return json({ error: "google_play_not_configured" }, 503);

    const authorization = req.headers.get("Authorization") || "";
    const jwt = authorization.replace(/^Bearer\s+/i, "");
    if (!jwt || jwt === authorization) return json({ error: "authentication_required" }, 401);
    const authClient = createClient(url, anonKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: authData, error: authError } = await authClient.auth.getUser(jwt);
    if (authError || !authData.user) return json({ error: "invalid_session" }, 401);
    const userId = authData.user.id;

    const body = await req.json().catch(() => ({}));
    const householdId = String(body.household_id || "");
    const productId = String(body.product_id || "");
    const purchaseToken = String(body.purchase_token || "");
    if (!/^[0-9a-f-]{36}$/i.test(householdId) || !productId || productId.length > 160 || !purchaseToken || purchaseToken.length > 4096) {
      return json({ error: "invalid_purchase_request" }, 400);
    }

    const account = JSON.parse(accountRaw);
    if (!account.client_email || !account.private_key) return json({ error: "google_service_account_invalid" }, 503);
    const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: household, error: householdError } = await admin.from("households")
      .select("id,owner_user_id,plan_code").eq("id", householdId).maybeSingle();
    if (householdError || !household) return json({ error: "household_not_found" }, 404);
    let isAdmin = household.owner_user_id === userId;
    if (!isAdmin) {
      const { data: membership } = await admin.from("household_members").select("role,status")
        .eq("household_id", householdId).eq("user_id", userId).maybeSingle();
      isAdmin = membership?.role === "admin" && membership?.status === "active";
    }
    if (!isAdmin) return json({ error: "household_admin_required" }, 403);

    const googleToken = await googleAccessToken(account);
    const subscriptionProductIds = ["nossacasa_casal", "nossacasa_familia", "nossacasa_integrante_adicional"];

    if (subscriptionProductIds.includes(productId)) {
      const lookupUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
        encodeURIComponent(packageName) + "/purchases/subscriptionsv2/tokens/" + encodeURIComponent(purchaseToken);
      const lookup = await fetch(lookupUrl, { headers: { Authorization: "Bearer " + googleToken, Accept: "application/json" } });
      const purchase = await lookup.json().catch(() => ({}));
      if (!lookup.ok) {
        console.error("Google subscriptionsv2 lookup failed", lookup.status);
        return json({ error: "google_subscription_lookup_failed" }, 502);
      }
      const lineItems = Array.isArray(purchase.lineItems) ? purchase.lineItems : [];
      if (lineItems.length !== 1) return json({ error: "unsupported_subscription_line_items" }, 409);
      const item = lineItems[0];
      const googleProductId = String(item.productId || "");
      const basePlanId = String(item.offerDetails?.basePlanId || "");
      const expiresAt = String(item.expiryTime || "");
      if (googleProductId !== productId || !basePlanId || !expiresAt || Number.isNaN(Date.parse(expiresAt))) {
        return json({ error: "invalid_google_subscription_resource" }, 409);
      }
      const externalId = purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId;
      if (!externalId || externalId !== await obfuscatedAccountId(userId)) return json({ error: "purchase_account_mismatch" }, 403);

      const { data: product, error: productError } = await admin.from("store_products")
        .select("id,product_kind,purchase_type,google_product_id,base_plan_id,active,recurring")
        .eq("store", "google_play").eq("google_product_id", googleProductId)
        .eq("base_plan_id", basePlanId).eq("active", true).eq("recurring", true)
        .eq("purchase_type", "subscription").maybeSingle();
      if (productError || !product) return json({ error: "product_unavailable" }, 404);

      const status = mapSubscriptionState(String(purchase.subscriptionState || ""));
      const autoRenewing = Boolean(item.autoRenewingPlan?.autoRenewEnabled);
      const orderId = String(item.latestSuccessfulOrderId || purchase.latestOrderId || "");
      const acknowledgementState = String(purchase.acknowledgementState || "ACKNOWLEDGEMENT_STATE_UNSPECIFIED");
      const { data: grant, error: grantError } = await admin.rpc("apply_google_play_subscription", {
        p_user_id: userId, p_household_id: householdId, p_product_id: product.id,
        p_purchase_token: purchaseToken, p_order_id: orderId, p_subscription_status: status,
        p_expires_at: expiresAt, p_auto_renewing: autoRenewing,
        p_linked_purchase_token: String(purchase.linkedPurchaseToken || ""),
        p_acknowledgement_state: acknowledgementState,
      });
      if (grantError) {
        const known = ["household_not_found", "household_admin_required", "product_unavailable",
          "purchase_token_already_used", "shared_plan_required", "unsupported_subscription_product"];
        const code = known.find(v => (grantError.message || "").includes(v));
        console.error("Subscription entitlement update failed", code || "grant_failed");
        return json({ error: code || "subscription_grant_failed" }, code ? 409 : 500);
      }

      let acknowledgementPending = false;
      if (acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING" && status === "active") {
        const ackUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
          encodeURIComponent(packageName) + "/purchases/subscriptions/" + encodeURIComponent(productId) +
          "/tokens/" + encodeURIComponent(purchaseToken) + ":acknowledge";
        const ack = await fetch(ackUrl, {
          method: "POST", headers: { Authorization: "Bearer " + googleToken, "Content-Type": "application/json" },
          body: JSON.stringify({}),
        });
        acknowledgementPending = !ack.ok;
        if (acknowledgementPending) console.error("Google subscription acknowledgement pending", ack.status);
      }
      return json({ status: grant?.status || "processed", subscription_status: status,
        expires_at: expiresAt, acknowledgement_pending: acknowledgementPending }, acknowledgementPending ? 202 : 200);
    }

    // Legacy one-time products remain supported for already-owned lifetime plans and the finance add-on.
    const { data: product, error: productError } = await admin.from("store_products")
      .select("id,product_kind,purchase_type,google_product_id,active")
      .eq("id", productId).eq("store", "google_play").maybeSingle();
    if (productError || !product) return json({ error: "product_unavailable" }, 404);

    const { data: existingTransaction } = await admin.from("store_transactions")
      .select("id,user_id,household_id,product_id,status")
      .eq("store", "google_play").eq("purchase_token", purchaseToken).maybeSingle();
    const alreadyOwnedByUser = existingTransaction?.status === "verified" &&
      existingTransaction.user_id === userId &&
      existingTransaction.household_id === householdId &&
      existingTransaction.product_id === product.id;
    if (!product.active && !alreadyOwnedByUser) return json({ error: "product_unavailable" }, 404);

    const googleProductId = String(product.google_product_id || product.id);
    const lookupUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
      encodeURIComponent(packageName) + "/purchases/products/" + encodeURIComponent(googleProductId) +
      "/tokens/" + encodeURIComponent(purchaseToken);
    const lookup = await fetch(lookupUrl, { headers: { Authorization: "Bearer " + googleToken, Accept: "application/json" } });
    const purchase = await lookup.json().catch(() => ({}));
    if (!lookup.ok) {
      console.error("Google product purchase lookup failed", lookup.status);
      return json({ error: "google_purchase_lookup_failed" }, 502);
    }
    if (Number(purchase.purchaseState) !== 0 || Number(purchase.quantity || 1) !== 1) {
      return json({ error: "purchase_not_completed" }, 409);
    }
    const externalId = purchase.obfuscatedExternalAccountId;
    if (!alreadyOwnedByUser && (!externalId || externalId !== await obfuscatedAccountId(userId))) {
      return json({ error: "purchase_account_mismatch" }, 403);
    }
    if (externalId && externalId !== await obfuscatedAccountId(userId)) {
      return json({ error: "purchase_account_mismatch" }, 403);
    }

    const orderId = String(purchase.orderId || "");
    const { data: grant, error: grantError } = await admin.rpc("confirm_google_play_purchase", {
      p_user_id: userId, p_household_id: householdId, p_product_id: product.id,
      p_purchase_token: purchaseToken, p_order_id: orderId, p_quantity: Number(purchase.quantity || 1),
    });
    if (grantError) {
      const known = ["household_not_found", "household_admin_required", "product_unavailable",
        "purchase_token_already_used", "plan_already_active", "plan_downgrade_not_allowed",
        "shared_plan_required", "feature_already_active"];
      const code = known.find(v => (grantError.message || "").includes(v));
      console.error("Google Play purchase grant failed", code || "grant_failed");
      return json({ error: code || "purchase_verification_failed" }, code ? 409 : 500);
    }

    let acknowledgementPending = false;
    if (!alreadyOwnedByUser && Number(purchase.acknowledgementState) === 0) {
      const action = product.purchase_type === "consumable" ? ":consume" : ":acknowledge";
      const actionUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
        encodeURIComponent(packageName) + "/purchases/products/" + encodeURIComponent(googleProductId) +
        "/tokens/" + encodeURIComponent(purchaseToken) + action;
      const ack = await fetch(actionUrl, {
        method: "POST", headers: { Authorization: "Bearer " + googleToken, "Content-Type": "application/json" },
        body: JSON.stringify({}),
      });
      acknowledgementPending = !ack.ok;
      if (acknowledgementPending) console.error("Google Play one-time purchase acknowledgement pending", ack.status);
    }
    return json({ status: grant?.status || "verified", acknowledgement_pending: acknowledgementPending });
  } catch (error) {
    console.error("Google Play verification error", error instanceof Error ? error.message : "unknown");
    return json({ error: "purchase_verification_failed" }, 500);
  }
});
