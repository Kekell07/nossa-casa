import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

const allowedCategories = new Set([
  "infrastructure", "platform", "domain", "email", "notifications",
  "tools", "taxes", "accounting", "other",
]);
const allowedRecurrences = new Set(["one_time", "monthly", "annual"]);

function b64url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function encodeJwtPart(value: unknown): string {
  return b64url(new TextEncoder().encode(JSON.stringify(value)));
}
async function googleAccessToken(account: Record<string, string>): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const unsigned = encodeJwtPart({ alg: "RS256", typ: "JWT" }) + "." + encodeJwtPart({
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
    if (!url || !anonKey || !serviceKey) return json({ error: "server_not_configured" }, 503);

    const authorization = req.headers.get("Authorization") || "";
    const jwt = authorization.replace(/^Bearer\s+/i, "");
    if (!jwt || jwt === authorization) return json({ error: "authentication_required" }, 401);

    const authClient = createClient(url, anonKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: authData, error: authError } = await authClient.auth.getUser(jwt);
    if (authError || !authData.user) return json({ error: "invalid_session" }, 401);

    const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: adminRole, error: roleError } = await admin.rpc("get_platform_admin_role", { p_user_id: authData.user.id });
    if (roleError) {
      console.error("Admin role check failed", roleError.code || "role_check_error");
      return json({ error: "admin_authorization_unavailable" }, 503);
    }
    if (!adminRole) return json({ error: "admin_access_required" }, 403);

    const body = await req.json().catch(() => ({}));
    const action = typeof body.action === "string" ? body.action : "";
    const readActions = new Set(["users", "subscriptions", "finance", "costs", "audit", "plans"]);
    const roleActions: Record<string, Set<string>> = {
      owner: new Set(["users", "set_user_access", "resync_google_play_user", "subscriptions", "finance", "costs", "save_cost", "audit", "admin_roles", "set_admin_role", "plans", "grant_plan_courtesy", "revoke_plan_courtesy"]),
      admin: new Set(["users", "set_user_access", "resync_google_play_user", "subscriptions", "finance", "costs", "save_cost", "audit", "plans", "grant_plan_courtesy", "revoke_plan_courtesy"]),
      finance: new Set(["subscriptions", "finance", "costs", "save_cost"]),
      support: new Set(["users", "set_user_access", "subscriptions"]),
      viewer: readActions,
    };
    if (!roleActions[String(adminRole)]?.has(action)) return json({ error: "admin_permission_denied" }, 403);
    const page = Math.max(1, Math.min(100, Number(body.page) || 1));
    const perPage = Math.max(1, Math.min(100, Number(body.per_page) || 50));

    let result: unknown;
    switch (action) {
      case "plans": {
        const { data: products, error } = await admin.from("store_products")
          .select("id,plan_code,store,purchase_type,seats_included,active,product_kind,amount_minor,currency,google_product_id,base_plan_id,billing_period,recurring")
          .order("plan_code", { ascending: true });
        if (error) throw new Error("plans_query_failed");
        const { data: transactions, error: txError } = await admin.from("store_transactions")
          .select("product_id,subscription_status,status").limit(5000);
        if (txError) throw new Error("plans_transactions_query_failed");
        const counts = new Map<string, number>();
        for (const tx of transactions || []) {
          if (tx.subscription_status === "active" || tx.status === "verified") {
            counts.set(tx.product_id, (counts.get(tx.product_id) || 0) + 1);
          }
        }
        result = { plans: (products || []).map((p) => ({ ...p, recorded_purchases: counts.get(p.id) || 0 })) };
        break;
      }
      case "admin_roles": {
        if (adminRole !== "owner") return json({ error: "owner_required" }, 403);
        const { data: roles, error } = await admin.rpc("admin_list_platform_admins");
        if (error) throw new Error("admin_roles_query_failed");
        const { data: authUsers, error: usersError } = await admin.auth.admin.listUsers({ page: 1, perPage: 1000 });
        if (usersError) throw new Error("admin_roles_users_query_failed");
        const emailById = new Map(authUsers.users.map((u) => [u.id, u.email || ""]));
        const roleRows = Array.isArray(roles) ? roles as Array<Record<string, unknown>> : [];
        result = { administrators: roleRows.map((x) => ({ ...x, email: emailById.get(String(x.user_id)) || "" })) };
        break;
      }
      case "set_admin_role": {
        if (adminRole !== "owner") return json({ error: "owner_required" }, 403);
        const email = String(body.email || "").trim().toLowerCase();
        const role = String(body.role || "viewer");
        const active = body.active !== false;
        if (!email.includes("@") || !["admin", "finance", "support", "viewer"].includes(role)) {
          return json({ error: "invalid_admin_role_data" }, 400);
        }
        const { data: authUsers, error: usersError } = await admin.auth.admin.listUsers({ page: 1, perPage: 1000 });
        if (usersError) throw new Error("admin_user_lookup_failed");
        const target = authUsers.users.find((u) => (u.email || "").toLowerCase() === email);
        if (!target) return json({ error: "admin_user_not_found", message: "O usuário precisa criar uma conta no Nossa Casa antes de receber uma função administrativa." }, 404);
        if (target.id === authData.user.id) return json({ error: "owner_protected" }, 403);
        const { data: saved, error } = await admin.rpc("admin_upsert_platform_admin", {
          p_user_id: target.id, p_role: role, p_active: active, p_actor: authData.user.id
        });
        if (error) throw new Error("admin_role_save_failed");
        result = { email, ...(saved || {}) };
        break;
      }
      case "users": {
        const { data, error } = await admin.auth.admin.listUsers({ page, perPage: perPage + 1 });
        if (error) throw new Error("users_query_failed");
        const pageUsers = data.users.slice(0, perPage);
        const ids = pageUsers.map((u) => u.id);
        const [profilesResult, membershipsResult, householdsResult, transactionsResult, courtesiesResult] = ids.length
          ? await Promise.all([
              admin.from("profiles").select("user_id,display_name,created_at").in("user_id", ids),
              admin.from("household_members").select("user_id,household_id,role,status").in("user_id", ids),
              admin.from("households").select("id,owner_user_id,name,plan_code").in("owner_user_id", ids),
              admin.from("store_transactions").select("id,user_id,household_id,product_id,status,subscription_status,store,created_at,verified_at,refunded_at,expires_at,auto_renewing,order_id,latest_order_id,store_transaction_id").in("user_id", ids).order("created_at", { ascending: false }).limit(5000),
              admin.from("admin_plan_courtesies").select("id,user_id,household_id,plan_code,reason,granted_by,starts_at,ends_at,revoked_at,revoked_by,revoke_reason,created_at").in("user_id", ids).order("created_at", { ascending: false }),
            ])
          : [{ data: [], error: null }, { data: [], error: null }, { data: [], error: null }, { data: [], error: null }, { data: [], error: null }];
        if (profilesResult.error || membershipsResult.error || householdsResult.error || transactionsResult.error || courtesiesResult.error) throw new Error("users_query_failed");
        const transactionRows = transactionsResult.data || [];
        const productIds = [...new Set(transactionRows.map((x) => x.product_id))];
        const productsResult = productIds.length
          ? await admin.from("store_products").select("id,plan_code,product_kind,billing_period,amount_minor,currency").in("id", productIds)
          : { data: [], error: null };
        if (productsResult.error) throw new Error("users_products_query_failed");
        const profiles = new Map((profilesResult.data || []).map((p) => [p.user_id, p]));
        const products = new Map((productsResult.data || []).map((p) => [p.id, p]));
        const memberships = membershipsResult.data || [];
        const homes = householdsResult.data || [];
        const courtesies = courtesiesResult.data || [];
        const latestByUser = new Map<string, Record<string, unknown>>();
        for (const tx of transactionRows) if (!latestByUser.has(tx.user_id)) latestByUser.set(tx.user_id, tx);
        result = {
          page, per_page: perPage, has_more: data.users.length > perPage,
          users: pageUsers.map((u) => {
            const latest = latestByUser.get(u.id);
            const product = latest ? products.get(String(latest.product_id)) : null;
            return {
              id: u.id,
              email: u.email || "",
              created_at: u.created_at,
              last_sign_in_at: u.last_sign_in_at,
              banned_until: u.banned_until,
              is_banned: Boolean(u.banned_until && Date.parse(u.banned_until) > Date.now()),
              display_name: profiles.get(u.id)?.display_name || "",
              households: memberships.filter((m) => m.user_id === u.id).length,
              owned_households: homes.filter((h) => h.owner_user_id === u.id).map((h) => ({
                id: h.id, name: h.name, plan_code: h.plan_code,
              })),
              transaction_history: transactionRows.filter((tx) => tx.user_id === u.id).map((tx) => {
                const txProduct = products.get(String(tx.product_id));
                return { ...tx, product: txProduct || null,
                  amount_minor: txProduct?.amount_minor ?? null,
                  amount_source: txProduct?.amount_minor != null ? "catalog" : "not_available" };
              }),
              plan_courtesies: courtesies.filter((c) => c.user_id === u.id),
              current_subscription: latest ? {
                id: latest.id,
                status: latest.subscription_status || latest.status,
                transaction_status: latest.status,
                product_id: latest.product_id,
                plan_code: product?.plan_code || latest.product_id,
                billing_period: product?.billing_period || null,
                amount_minor: product?.amount_minor ?? null,
                currency: product?.currency || null,
                store: latest.store,
                started_at: latest.created_at,
                expires_at: latest.expires_at,
                auto_renewing: latest.auto_renewing,
              } : null,
            };
          }),
        };
        break;
      }

      case "grant_plan_courtesy": {
        const targetId = String(body.user_id || "");
        const householdId = String(body.household_id || "");
        const planCode = String(body.plan_code || "");
        const durationDays = Number(body.duration_days);
        const reason = String(body.reason || "").trim();
        const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
        if (!uuidPattern.test(targetId) || !uuidPattern.test(householdId) ||
            !["casal", "familia"].includes(planCode) || !Number.isInteger(durationDays) ||
            durationDays < 1 || durationDays > 3650 || reason.length < 3 || reason.length > 500) {
          return json({ error: "invalid_courtesy_data" }, 400);
        }
        const { data, error } = await admin.rpc("admin_grant_plan_courtesy", {
          p_actor: authData.user.id, p_user_id: targetId, p_household_id: householdId,
          p_plan_code: planCode, p_duration_days: durationDays, p_reason: reason,
        });
        if (error) throw new Error(error.message || "courtesy_grant_failed");
        result = { courtesy: data };
        break;
      }
      case "revoke_plan_courtesy": {
        const grantId = String(body.grant_id || "");
        const reason = String(body.reason || "").trim();
        const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
        if (!uuidPattern.test(grantId) || reason.length < 3 || reason.length > 500) {
          return json({ error: "invalid_courtesy_revoke_data" }, 400);
        }
        const { data, error } = await admin.rpc("admin_revoke_plan_courtesy", {
          p_actor: authData.user.id, p_grant_id: grantId, p_reason: reason,
        });
        if (error) throw new Error(error.message || "courtesy_revoke_failed");
        result = { courtesy: data };
        break;
      }
      case "set_user_access": {
        const targetId = String(body.user_id || "");
        const active = body.active === true;
        const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
        if (!uuidPattern.test(targetId)) return json({ error: "invalid_user_id" }, 400);
        if (targetId === authData.user.id) return json({ error: "cannot_change_own_access" }, 403);
        const { data: targetAllowed, error: targetCheckError } = await admin.rpc("admin_assert_user_access_target", { p_target: targetId });
        if (targetCheckError || targetAllowed !== true) return json({ error: "administrator_account_protected" }, 403);

        const banUntil = active ? null : new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();
        const { data: updatedUser, error: updateError } = await admin.auth.admin.updateUserById(
          targetId,
          { ban_duration: active ? "none" : "168h" },
        );
        if (updateError || !updatedUser.user) throw new Error("user_access_update_failed");
        const { error: auditChangeError } = await admin.rpc("admin_record_user_access_change", {
          p_actor: authData.user.id,
          p_target: targetId,
          p_action: active ? "user.reactivated" : "user.suspended",
          p_ban_until: banUntil,
        });
        if (auditChangeError) throw new Error("user_access_audit_failed");
        result = { user_id: targetId, active, banned_until: updatedUser.user.banned_until || null };
        break;
      }
      case "resync_google_play_user": {
        if (adminRole !== "owner" && adminRole !== "admin") return json({ error: "admin_required" }, 403);
        const targetId = String(body.user_id || "");
        const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
        if (!uuidPattern.test(targetId)) return json({ error: "invalid_user_id" }, 400);
        const accountRaw = Deno.env.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON") || "";
        if (!accountRaw) return json({ error: "google_play_not_configured" }, 503);
        const packageName = Deno.env.get("GOOGLE_PLAY_PACKAGE_NAME") || "br.com.nossacasa";
        const account = JSON.parse(accountRaw);
        if (!account.client_email || !account.private_key) return json({ error: "google_service_account_invalid" }, 503);
        const { data: transactions, error: txError } = await admin.from("store_transactions")
          .select("id,user_id,household_id,product_id,purchase_token,store,updated_at")
          .eq("user_id", targetId).eq("store", "google_play")
          .not("purchase_token", "is", null)
          .order("updated_at", { ascending: false }).limit(100);
        if (txError) throw new Error("google_play_transactions_query_failed");
        const productIds = [...new Set((transactions || []).map(x => x.product_id).filter(Boolean))];
        const { data: products, error: productError } = productIds.length
          ? await admin.from("store_products")
              .select("id,google_product_id,base_plan_id,recurring,active")
              .in("id", productIds)
          : { data: [], error: null };
        if (productError) throw new Error("google_play_products_query_failed");
        const productById = new Map((products || []).map(x => [x.id, x]));
        const seenTokens = new Set<string>();
        const candidates = (transactions || []).filter(x => {
          const token = String(x.purchase_token || "");
          const product = productById.get(x.product_id);
          if (!token || seenTokens.has(token) || !product?.recurring || !product.active) return false;
          seenTokens.add(token);
          return true;
        });
        const googleToken = candidates.length ? await googleAccessToken(account) : "";
        const expectedAccountId = await obfuscatedAccountId(targetId);
        let updated = 0;
        let failed = 0;
        let skipped = (transactions || []).length - candidates.length;
        for (const tx of candidates) {
          try {
            if (!tx.household_id) { failed++; continue; }
            const product = productById.get(tx.product_id);
            if (!product) { failed++; continue; }
            const token = String(tx.purchase_token);
            const lookupUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
              encodeURIComponent(packageName) + "/purchases/subscriptionsv2/tokens/" + encodeURIComponent(token);
            const lookup = await fetch(lookupUrl, {
              headers: { Authorization: "Bearer " + googleToken, Accept: "application/json" },
            });
            const purchase = await lookup.json().catch(() => ({}));
            if (!lookup.ok) { failed++; continue; }
            const lineItems = Array.isArray(purchase.lineItems) ? purchase.lineItems : [];
            if (lineItems.length !== 1) { failed++; continue; }
            const item = lineItems[0];
            const googleProductId = String(item.productId || "");
            const basePlanId = String(item.offerDetails?.basePlanId || "");
            const expiresAt = String(item.expiryTime || "");
            const externalId = purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId;
            if (googleProductId !== product.google_product_id || basePlanId !== product.base_plan_id ||
                !expiresAt || Number.isNaN(Date.parse(expiresAt)) || externalId !== expectedAccountId) {
              failed++;
              continue;
            }
            const status = mapSubscriptionState(String(purchase.subscriptionState || ""));
            const acknowledgementState = String(purchase.acknowledgementState || "ACKNOWLEDGEMENT_STATE_UNSPECIFIED");
            const { error: grantError } = await admin.rpc("apply_google_play_subscription", {
              p_user_id: targetId,
              p_household_id: tx.household_id,
              p_product_id: product.id,
              p_purchase_token: token,
              p_order_id: String(item.latestSuccessfulOrderId || purchase.latestOrderId || ""),
              p_subscription_status: status,
              p_expires_at: expiresAt,
              p_auto_renewing: Boolean(item.autoRenewingPlan?.autoRenewEnabled),
              p_linked_purchase_token: String(purchase.linkedPurchaseToken || ""),
              p_acknowledgement_state: acknowledgementState,
            });
            if (grantError) { failed++; continue; }
            if (acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING" && status === "active") {
              const ackUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
                encodeURIComponent(packageName) + "/purchases/subscriptions/" + encodeURIComponent(googleProductId) +
                "/tokens/" + encodeURIComponent(token) + ":acknowledge";
              await fetch(ackUrl, {
                method: "POST",
                headers: { Authorization: "Bearer " + googleToken, "Content-Type": "application/json" },
                body: JSON.stringify({}),
              });
            }
            updated++;
          } catch (_) {
            failed++;
          }
        }
        const { error: resyncAuditError } = await admin.from("admin_operations_audit").insert({
          actor_user_id: authData.user.id,
          actor_role: String(adminRole),
          action: "google_play.resync",
          resource_type: "user",
          resource_id: targetId,
          details: { checked: candidates.length, updated, failed, skipped },
        });
        if (resyncAuditError) throw new Error("google_play_resync_audit_failed");
        result = { user_id: targetId, checked: candidates.length, updated, failed, skipped };
        break;
      }
      case "subscriptions": {
        const { data, error } = await admin.from("store_transactions")
          .select("id,store,product_id,user_id,household_id,status,subscription_status,expires_at,auto_renewing,created_at,verified_at,last_verified_at,order_id,latest_order_id")
          .order("created_at", { ascending: false }).range((page - 1) * perPage, page * perPage + perPage - 1);
        if (error) throw new Error("subscriptions_query_failed");
        const { data: attempts, error: attemptsError } = await admin.from("payment_attempts")
          .select("id,user_id,household_id,store,product_id,status,created_at,expires_at,provider_order_id,provider_reference_id")
          .order("created_at", { ascending: false }).range((page - 1) * perPage, page * perPage + perPage - 1);
        if (attemptsError) throw new Error("payment_attempts_query_failed");
        const hasMore = (data || []).length > perPage;
        const hasMoreAttempts = (attempts || []).length > perPage;
        const pageRows = (data || []).slice(0, perPage);
        const pageAttempts = (attempts || []).slice(0, perPage);
        const allUserIds = [...new Set([...pageRows.map((x) => x.user_id), ...pageAttempts.map((x) => x.user_id)])];
        const allProductIds = [...new Set([...pageRows.map((x) => x.product_id), ...pageAttempts.map((x) => x.product_id)])];
        const [productsResult, profilesResult] = await Promise.all([
          allProductIds.length
            ? admin.from("store_products").select("id,plan_code,product_kind,billing_period,amount_minor,currency,recurring").in("id", allProductIds)
            : Promise.resolve({ data: [], error: null }),
          allUserIds.length
            ? admin.from("profiles").select("user_id,display_name").in("user_id", allUserIds)
            : Promise.resolve({ data: [], error: null }),
        ]);
        if (productsResult.error || profilesResult.error) throw new Error("subscriptions_query_failed");
        const products = new Map((productsResult.data || []).map((x) => [x.id, x]));
        const profiles = new Map((profilesResult.data || []).map((x) => [x.user_id, x]));
        result = {
          page, per_page: perPage, has_more: hasMore, has_more_attempts: hasMoreAttempts,
          subscriptions: pageRows.map((x) => ({
            ...x,
            product: products.get(x.product_id) || null,
            display_name: profiles.get(x.user_id)?.display_name || "",
          })),
          payment_attempts: pageAttempts.map((x) => ({
            ...x,
            product: products.get(x.product_id) || null,
            display_name: profiles.get(x.user_id)?.display_name || "",
          })),
        };
        break;
      }
      case "finance": {
        const { data: transactions, error: transactionError } = await admin.from("store_transactions")
          .select("id,store,product_id,status,subscription_status,created_at,verified_at,refunded_at,expires_at")
          .order("created_at", { ascending: false }).range(0, 49);
        if (transactionError) throw new Error("finance_transactions_query_failed");
        const productIds = [...new Set((transactions || []).map((x) => x.product_id))];
        const [productsResult, costsResult] = await Promise.all([
          productIds.length
            ? admin.from("store_products").select("id,plan_code,product_kind,amount_minor,currency,billing_period,recurring").in("id", productIds)
            : Promise.resolve({ data: [], error: null }),
          admin.rpc("admin_list_cost_entries"),
        ]);
        if (productsResult.error || costsResult.error) throw new Error("finance_details_query_failed");
        const products = new Map((productsResult.data || []).map((x) => [x.id, x]));
        result = {
          transactions: (transactions || []).map((x) => ({ ...x, product: products.get(x.product_id) || null })),
          costs: Array.isArray(costsResult.data) ? costsResult.data : [],
          note: "Valores do catálogo não representam receita recebida. A conciliação depende dos relatórios oficiais da Google Play.",
        };
        break;
      }
      case "costs": {
        const { data, error } = await admin.rpc("admin_list_cost_entries");
        if (error) throw new Error("costs_query_failed");
        result = { costs: Array.isArray(data) ? data : [] };
        break;
      }
      case "save_cost": {
        const description = String(body.description || "").trim();
        const category = String(body.category || "other");
        const amountMinor = Number(body.amount_minor);
        const recurrence = String(body.recurrence || "one_time");
        const effectiveOn = String(body.effective_on || new Date().toISOString().slice(0, 10));
        if (description.length < 2 || description.length > 240 || !allowedCategories.has(category) ||
            !Number.isSafeInteger(amountMinor) || amountMinor < 0 || !allowedRecurrences.has(recurrence) ||
            !/^\d{4}-\d{2}-\d{2}$/.test(effectiveOn)) {
          return json({ error: "invalid_cost_data" }, 400);
        }
        const { data, error } = await admin.rpc("admin_save_cost_entry", {
          p_id: typeof body.id === "string" ? body.id : null,
          p_description: description,
          p_category: category,
          p_amount_minor: amountMinor,
          p_effective_on: effectiveOn,
          p_recurrence: recurrence,
          p_notes: String(body.notes || "").slice(0, 2000),
          p_actor: authData.user.id,
        });
        if (error) throw new Error("cost_save_failed");
        result = { cost: data };
        break;
      }
      case "audit": {
        const { data, error } = await admin.rpc("admin_list_audit_entries", { p_limit: perPage });
        if (error) throw new Error("audit_query_failed");
        const { data: operations, error: operationsError } = await admin.from("admin_operations_audit")
          .select("id,actor_user_id,actor_role,action,resource_type,resource_id,details,created_at")
          .order("created_at", { ascending: false }).limit(perPage);
        if (operationsError) throw new Error("operations_audit_query_failed");
        result = { events: Array.isArray(data) ? data : [], operations: operations || [], page: 1, per_page: perPage };
        break;
      }
      default:
        return json({ error: "unknown_admin_action" }, 400);
    }

    const { error: auditError } = await admin.rpc("record_platform_admin_access", { p_user_id: authData.user.id });
    if (auditError) throw new Error("admin_audit_write_failed");
    return json({ action, data: result });
  } catch (error) {
    console.error("Admin management request failed", error instanceof Error ? error.message : "unknown_error");
    return json({ error: "admin_management_unavailable" }, 500);
  }
});
