import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function encodeJson(value: unknown): string {
  return base64Url(new TextEncoder().encode(JSON.stringify(value)));
}

async function googleAccessToken(serviceAccount: Record<string, string>): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = encodeJson({ alg: "RS256", typ: "JWT" });
  const claim = encodeJson({
    iss: serviceAccount.client_email,
    scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: serviceAccount.token_uri || "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  });
  const unsigned = header + "." + claim;
  const pem = serviceAccount.private_key.replace(/\\n/g, "\n");
  const keyBytes = Uint8Array.from(
    atob(pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "")),
    (character) => character.charCodeAt(0),
  );
  const key = await crypto.subtle.importKey(
    "pkcs8",
    keyBytes,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = new Uint8Array(
    await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)),
  );
  const assertion = unsigned + "." + base64Url(signature);
  const tokenResponse = await fetch(serviceAccount.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const tokenBody = await tokenResponse.json().catch(() => ({}));
  if (!tokenResponse.ok || !tokenBody.access_token) {
    console.error("Google OAuth token exchange failed", tokenResponse.status);
    throw new Error("google_authorization_failed");
  }
  return String(tokenBody.access_token);
}

async function obfuscatedAccountId(userId: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(userId));
  return Array.from(new Uint8Array(digest))
    .map((value) => value.toString(16).padStart(2, "0"))
    .join("");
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
    const serviceAccountRaw = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON") || "";

    if (!url || !anonKey || !serviceKey || !serviceAccountRaw) {
      return json({ error: "google_play_not_configured" }, 503);
    }

    const authorization = req.headers.get("Authorization") || "";
    const accessToken = authorization.replace(/^Bearer\s+/i, "");
    if (!accessToken || accessToken === authorization) {
      return json({ error: "authentication_required" }, 401);
    }

    const authClient = createClient(url, anonKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await authClient.auth.getUser(accessToken);
    if (authError || !authData.user) return json({ error: "invalid_session" }, 401);
    const userId = authData.user.id;

    const body = await req.json().catch(() => ({}));
    const householdId = String(body.household_id || "");
    const productId = String(body.product_id || "");
    const purchaseToken = String(body.purchase_token || "");
    if (!/^[0-9a-f-]{36}$/i.test(householdId) || !productId || productId.length > 160 ||
        !purchaseToken || purchaseToken.length > 4096) {
      return json({ error: "invalid_purchase_request" }, 400);
    }

    const serviceAccount = JSON.parse(serviceAccountRaw);
    if (!serviceAccount.client_email || !serviceAccount.private_key) {
      return json({ error: "google_service_account_invalid" }, 503);
    }

    const admin = createClient(url, serviceKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: product, error: productError } = await admin
      .from("store_products")
      .select("id,store,active,purchase_type,product_kind,plan_code,seats_included")
      .eq("id", productId)
      .eq("store", "google_play")
      .eq("active", true)
      .maybeSingle();

    if (productError || !product) return json({ error: "product_unavailable" }, 404);

    const googleToken = await googleAccessToken(serviceAccount);
    const purchaseUrl =
      "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
      encodeURIComponent(packageName) + "/purchases/products/" +
      encodeURIComponent(productId) + "/tokens/" + encodeURIComponent(purchaseToken);

    const verifyResponse = await fetch(purchaseUrl, {
      headers: { Authorization: "Bearer " + googleToken, Accept: "application/json" },
    });
    const purchase = await verifyResponse.json().catch(() => ({}));
    if (!verifyResponse.ok) {
      console.error("Google Play purchase lookup failed", verifyResponse.status);
      return json({ error: "google_purchase_lookup_failed" }, 502);
    }

    if ((purchase.productId && purchase.productId !== productId) ||
        (purchase.purchaseToken && purchase.purchaseToken !== purchaseToken) ||
        Number(purchase.purchaseState) !== 0 || Number(purchase.quantity || 1) !== 1) {
      return json({ error: Number(purchase.purchaseState) === 2 ? "purchase_pending" : "purchase_not_valid" }, 409);
    }

    const expectedAccountId = await obfuscatedAccountId(userId);
    if (purchase.obfuscatedExternalAccountId !== expectedAccountId) {
      return json({ error: "purchase_account_mismatch" }, 403);
    }

    const { data: grant, error: grantError } = await admin.rpc("confirm_google_play_purchase", {
      p_user_id: userId,
      p_household_id: householdId,
      p_product_id: productId,
      p_purchase_token: purchaseToken,
      p_order_id: String(purchase.orderId || ""),
      p_quantity: 1,
    });
    if (grantError) {
      const message = grantError.message || "";
      const known = [
        "household_not_found", "household_admin_required", "product_unavailable",
        "invalid_plan_product", "plan_already_active", "plan_downgrade_not_allowed",
        "shared_plan_required", "invalid_seat_product_type", "invalid_feature_product",
        "feature_already_active", "purchase_token_already_used",
      ];
      const code = known.find((item) => message.includes(item));
      console.error("Google Play entitlement grant failed", code || "grant_failed");
      return json({ error: code || "purchase_grant_failed" }, code ? 409 : 500);
    }

    let acknowledgementPending = false;
    const action = product.purchase_type === "consumable" ? "consume" : "acknowledge";
    const alreadyDone = action === "consume"
      ? Number(purchase.consumptionState) === 1
      : Number(purchase.acknowledgementState) === 1;

    if (!alreadyDone) {
      const actionResponse = await fetch(purchaseUrl + ":" + action, {
        method: "POST",
        headers: {
          Authorization: "Bearer " + googleToken,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({}),
      });
      if (!actionResponse.ok) {
        acknowledgementPending = true;
        console.error("Google Play purchase acknowledgement pending", actionResponse.status);
      }
    }

    return json({
      status: acknowledgementPending ? "verified_acknowledgement_pending" : String(grant?.status || "verified"),
      product_kind: product.product_kind,
      acknowledgement_pending: acknowledgementPending,
    }, acknowledgementPending ? 202 : 200);
  } catch (error) {
    console.error("Google Play verification error", error instanceof Error ? error.message : "unknown");
    return json({ error: "purchase_verification_failed" }, 500);
  }
});