import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.90.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

const roleActions: Record<string, Set<string>> = {
  owner: new Set(["statistics","notifications","save_campaign","send_campaign","send_individual_payment_reminder","cancel_campaign","support","update_ticket","reply_ticket","system","finance_imports","save_finance_import","settings","save_setting"]),
  admin: new Set(["statistics","notifications","save_campaign","send_campaign","send_individual_payment_reminder","cancel_campaign","support","update_ticket","reply_ticket","system","finance_imports","save_finance_import","settings"]),
  finance: new Set(["statistics","system","finance_imports","save_finance_import"]),
  support: new Set(["support","update_ticket","reply_ticket","send_individual_payment_reminder"]),
  viewer: new Set(["statistics","notifications","support","system","finance_imports","settings"]),
};

const sha256 = async (value: string) => {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  let adminClient: any = null;
  let actionForLog = "";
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
    adminClient = admin;
    const { data: role, error: roleError } = await admin.rpc("get_platform_admin_role", { p_user_id: authData.user.id });
    if (roleError) return json({ error: "admin_authorization_unavailable" }, 503);
    if (!role) return json({ error: "admin_access_required" }, 403);

    const body = await req.json().catch(() => ({}));
    const action = typeof body.action === "string" ? body.action : "";
    actionForLog = action;
    if (!roleActions[String(role)]?.has(action)) return json({ error: "admin_permission_denied" }, 403);
    let data: unknown = {};

    switch (action) {
      case "statistics": {
        const since = new Date(Date.now() - 90 * 86400000).toISOString();
        const [eventsResult, usersResult, newUsersResult, purchasesResult] = await Promise.all([
          admin.from("admin_app_events").select("user_id,event_name,occurred_at").gte("occurred_at", since).order("occurred_at", { ascending: true }).limit(20000),
          admin.from("profiles").select("user_id", { count: "exact", head: true }),
          admin.from("profiles").select("user_id", { count: "exact", head: true }).gte("created_at", new Date(Date.now() - 30 * 86400000).toISOString()),
          admin.from("store_transactions").select("id,user_id,household_id,original_transaction_id,product_id,status,subscription_status,created_at,updated_at,expires_at,refunded_at").order("created_at", { ascending: false }).limit(20000),
        ]);
        if (eventsResult.error || usersResult.error || newUsersResult.error || purchasesResult.error) throw new Error("statistics_query_failed");
        const events = eventsResult.data || [];
        const dayMap = new Map<string, Set<string>>();
        const eventMap = new Map<string, number>();
        const active7 = new Set<string>();
        const active30 = new Set<string>();
        const firstSeen = new Map<string, string>();
        const nowMs = Date.now();
        for (const event of events) {
          const day = String(event.occurred_at).slice(0, 10);
          if (event.event_name === "app_open" && event.user_id) {
            if (!dayMap.has(day)) dayMap.set(day, new Set());
            dayMap.get(day)!.add(event.user_id);
            if (!firstSeen.has(event.user_id)) firstSeen.set(event.user_id, day);
            if (Date.parse(event.occurred_at) >= nowMs - 7 * 86400000) active7.add(event.user_id);
            if (Date.parse(event.occurred_at) >= nowMs - 30 * 86400000) active30.add(event.user_id);
          }
          eventMap.set(event.event_name, (eventMap.get(event.event_name) || 0) + 1);
        }
        const today = new Date().toISOString().slice(0, 10);
        const dailyActive = Array.from(dayMap.entries()).map(([date, users]) => ({ date, active_users: users.size }));
        const eventCounts = Array.from(eventMap.entries()).map(([event, count]) => ({ event, count })).sort((a,b) => b.count-a.count);
        const tx = purchasesResult.data || [];
        const productIds = [...new Set(tx.map(x => x.product_id).filter(Boolean))];
        const { data: products, error: productsError } = productIds.length
          ? await admin.from("store_products").select("id,plan_code,product_kind,amount_minor,currency,billing_period,recurring").in("id", productIds)
          : { data: [], error: null };
        if (productsError) throw new Error("statistics_products_query_failed");
        const productById = new Map((products || []).map(x => [x.id, x]));
        const now = Date.now();
        const activeCandidates = tx.filter(x => {
          const product = productById.get(x.product_id);
          return x.status === "verified" && x.subscription_status === "active" &&
            (!x.expires_at || Date.parse(x.expires_at) > now) &&
            product?.recurring === true && product?.currency === "BRL";
        });
        const activeBySubscription = new Map<string, typeof activeCandidates[number]>();
        for (const row of activeCandidates) {
          const key = String(row.original_transaction_id || row.household_id || row.user_id || row.id);
          const previous = activeBySubscription.get(key);
          if (!previous || Date.parse(row.updated_at || row.created_at) > Date.parse(previous.updated_at || previous.created_at)) {
            activeBySubscription.set(key, row);
          }
        }
        const activeRecurring = [...activeBySubscription.values()];
        const monthlyRevenueMinor = activeRecurring.reduce((sum, x) => {
          const product = productById.get(x.product_id);
          const amount = Number(product?.amount_minor || 0);
          const period = String(product?.billing_period || "").toLowerCase();
          return sum + (period === "yearly" || period === "annual" ? Math.round(amount / 12) : period === "monthly" ? amount : 0);
        }, 0);
        const payingUsers = new Set(activeRecurring.map(x => x.user_id).filter(Boolean));
        const planCounts = new Map<string, number>();
        for (const row of activeRecurring) {
          const product = productById.get(row.product_id);
          const label = String(product?.plan_code || "outro");
          planCounts.set(label, (planCounts.get(label) || 0) + 1);
        }
        const churnedBySubscription = new Map<string, typeof tx[number]>();
        for (const row of tx) {
          if (!["cancelled","canceled","expired"].includes(String(row.subscription_status || "").toLowerCase()) ||
              !row.updated_at || Date.parse(row.updated_at) < now - 30 * 86400000) continue;
          const key = String(row.original_transaction_id || row.household_id || row.user_id || row.id);
          const previous = churnedBySubscription.get(key);
          if (!previous || Date.parse(row.updated_at) > Date.parse(previous.updated_at)) churnedBySubscription.set(key, row);
        }
        const churnedLast30d = churnedBySubscription.size;
        const churnDenominator = activeRecurring.length + churnedLast30d;
        const subscriptionMonths = new Map<string, { new_subscriptions: number; cancellations: number; delinquent: number }>();
        for (let offset = 2; offset >= 0; offset--) {
          const monthDate = new Date(Date.UTC(new Date().getUTCFullYear(), new Date().getUTCMonth() - offset, 1));
          const monthKey = monthDate.toISOString().slice(0, 7);
          subscriptionMonths.set(monthKey, { new_subscriptions: 0, cancellations: 0, delinquent: 0 });
        }
        for (const row of tx) {
          const createdMonth = String(row.created_at || "").slice(0, 7);
          const changedMonth = String(row.updated_at || "").slice(0, 7);
          if (subscriptionMonths.has(createdMonth) && row.status === "verified") subscriptionMonths.get(createdMonth)!.new_subscriptions++;
          if (subscriptionMonths.has(changedMonth) && ["cancelled","canceled","expired"].includes(String(row.subscription_status || "").toLowerCase())) subscriptionMonths.get(changedMonth)!.cancellations++;
          if (subscriptionMonths.has(changedMonth) && ["on_hold","grace_period"].includes(String(row.subscription_status || "").toLowerCase())) subscriptionMonths.get(changedMonth)!.delinquent++;
        }
        const subscription_monthly_series = [...subscriptionMonths.entries()].map(([month, values]) => ({ month, ...values }));
        const planDistribution = [...planCounts.entries()].map(([plan, subscriptions]) => ({
          plan, subscriptions, share_percent: activeRecurring.length ? Math.round(subscriptions / activeRecurring.length * 10000) / 100 : 0,
        })).sort((a,b) => b.subscriptions-a.subscriptions);
        const totalUsers = usersResult.count ?? 0;
        const buyers = new Set(tx.filter(x => x.status === "verified" && x.user_id).map(x => x.user_id));
        const cohort = Array.from(firstSeen.entries()).filter(([, first]) => Date.parse(first + "T00:00:00Z") <= nowMs - 7 * 86400000);
        const retainedD7 = cohort.filter(([userId, first]) => {
          const d7 = new Date(Date.parse(first + "T00:00:00Z") + 7 * 86400000).toISOString().slice(0,10);
          return dayMap.get(d7)?.has(userId) === true;
        }).length;
        data = {
          period_days: 90,
          total_users: totalUsers,
          new_users_30d: newUsersResult.count ?? 0,
          active_users_1d: dayMap.get(today)?.size ?? 0,
          active_users_7d: active7.size,
          active_users_30d: active30.size,
          buyers: buyers.size,
          conversion_rate_percent: totalUsers ? Math.round((buyers.size / totalUsers) * 10000) / 100 : null,
          d7_retention_percent: cohort.length ? Math.round((retainedD7 / cohort.length) * 10000) / 100 : null,
          d7_retention_cohort_size: cohort.length,
          events_recorded_90d: events.length,
          daily_active_users: dailyActive,
          event_counts: eventCounts,
          verified_transactions: tx.filter(x => x.status === "verified").length,
          active_subscriptions: activeRecurring.length,
          mrr_minor: monthlyRevenueMinor,
          arpu_minor: payingUsers.size ? Math.round(monthlyRevenueMinor / payingUsers.size) : 0,
          paying_subscribers: payingUsers.size,
          churned_subscriptions_30d: churnedLast30d,
          churn_rate_30d_percent: churnDenominator ? Math.round(churnedLast30d / churnDenominator * 10000) / 100 : null,
          plan_distribution: planDistribution,
          subscription_monthly_series,
          subscription_metrics_note: "MRR estimado apenas com assinaturas verificadas, ativas, recorrentes e em BRL. Planos anuais são divididos por 12. Cancelamentos usam updated_at nos últimos 30 dias; a taxa é uma estimativa operacional, não um relatório oficial da Google Play.",
          analytics_status: events.length ? "available" : "collecting",
          note: events.length ? "Indicadores calculados a partir de eventos de uso e eventos automáticos de cadastro, residência e compra." : "Ainda não há eventos de uso suficientes. A atividade diária e retenção serão preenchidas conforme os usuários abrirem o aplicativo.",
        };
        break;
      }
      case "notifications": {
        const { data: campaigns, error } = await admin.from("admin_notification_campaigns")
          .select("id,title,body,audience,status,scheduled_at,created_at,sent_at,recipient_count")
          .order("created_at", { ascending: false }).limit(100);
        if (error) throw new Error("campaigns_query_failed");
        const ids = (campaigns || []).map(x => x.id);
        const { data: recipients, error: recipientError } = ids.length
          ? await admin.from("admin_notification_recipients").select("campaign_id,status,notification_id").in("campaign_id", ids)
          : { data: [], error: null };
        if (recipientError) throw new Error("campaign_recipients_query_failed");
        const counts = new Map<string, { queued: number; delivered: number; failed: number }>();
        for (const row of recipients || []) {
          const item = counts.get(row.campaign_id) || { queued: 0, delivered: 0, failed: 0 };
          if (row.status === "delivered") item.delivered++;
          else if (row.status === "failed") item.failed++;
          else if (row.status === "queued") item.queued++;
          counts.set(row.campaign_id, item);
        }
        data = { campaigns: (campaigns || []).map(x => ({ ...x, delivery: counts.get(x.id) || { queued: 0, delivered: 0, failed: 0 } })) };
        break;
      }
      case "save_campaign": {
        const title = String(body.title || "").trim();
        const message = String(body.body || "").trim();
        const audience = String(body.audience || "all");
        const scheduledAt = body.scheduled_at ? new Date(String(body.scheduled_at)) : null;
        if (title.length < 2 || title.length > 80 || message.length < 2 || message.length > 1000 ||
            !["all","active_subscribers","free_users","new_users","inactive_users","admins_only"].includes(audience) ||
            (scheduledAt && Number.isNaN(scheduledAt.getTime()))) return json({ error: "invalid_campaign_data" }, 400);
        const { data: campaign, error } = await admin.from("admin_notification_campaigns").insert({
          title, body: message, audience, status: scheduledAt ? "scheduled" : "draft",
          scheduled_at: scheduledAt?.toISOString() || null, created_by: authData.user.id,
        }).select("id,title,body,audience,status,scheduled_at,created_at").single();
        if (error) throw new Error("campaign_save_failed");
        data = { campaign };
        break;
      }
      case "send_campaign": {
        const id = String(body.id || "");
        const { data: campaign, error } = await admin.from("admin_notification_campaigns")
          .update({ status: "scheduled", scheduled_at: new Date().toISOString(), updated_at: new Date().toISOString() })
          .eq("id", id).in("status", ["draft","scheduled"]).select("id,status,scheduled_at").maybeSingle();
        if (error) throw new Error("campaign_schedule_failed");
        if (!campaign) return json({ error: "campaign_not_sendable" }, 409);
        data = { campaign, message: "Campanha colocada na fila de envio. O processador verifica a fila a cada minuto." };
        break;
      }
      case "send_individual_payment_reminder": {
        const userId = String(body.user_id || "");
        const title = String(body.title || "Regularize sua assinatura").trim();
        const message = String(body.body || "Há uma pendência na sua assinatura. Consulte a Google Play para verificar as opções de pagamento.").trim();
        const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
        if (!uuidPattern.test(userId) || title.length < 2 || title.length > 80 || message.length < 2 || message.length > 500) return json({ error: "invalid_payment_reminder" }, 400);
        const { data: target, error: targetError } = await admin.from("profiles").select("user_id").eq("user_id", userId).maybeSingle();
        if (targetError) throw new Error("payment_reminder_user_lookup_failed");
        if (!target) return json({ error: "payment_reminder_user_not_found" }, 404);
        const playUrl = "https://play.google.com/store/account/subscriptions";
        const { data: notification, error } = await admin.from("notifications").insert({
          user_id: userId, category: "subscription", event_type: "admin_payment_reminder", title, body: message,
          data: { url: playUrl, source: "admin_individual_payment_reminder" },
        }).select("id,user_id,title,created_at").single();
        if (error) throw new Error("payment_reminder_queue_failed");
        data = { notification, queued: true, destination: playUrl, message: "Lembrete individual adicionado à fila de notificações. A entrega depende de dispositivo com token push ativo." };
        break;
      }
      case "cancel_campaign": {
        const id = String(body.id || "");
        const { data: campaign, error } = await admin.from("admin_notification_campaigns")
          .update({ status: "cancelled", updated_at: new Date().toISOString() })
          .eq("id", id).in("status", ["draft","scheduled"]).select("id,status").maybeSingle();
        if (error) throw new Error("campaign_cancel_failed");
        if (!campaign) return json({ error: "campaign_not_cancellable" }, 409);
        data = { campaign };
        break;
      }
      case "support": {
        const { data: tickets, error } = await admin.from("admin_support_tickets")
          .select("id,user_id,subject,status,priority,category,assigned_admin,created_at,updated_at,resolved_at")
          .order("updated_at", { ascending: false }).limit(100);
        if (error) throw new Error("support_query_failed");
        const ids = (tickets || []).map(x => x.id);
        const { data: messages, error: messagesError } = ids.length
          ? await admin.from("admin_support_messages").select("id,ticket_id,author_user_id,author_kind,message,created_at").in("ticket_id", ids).order("created_at", { ascending: true })
          : { data: [], error: null };
        if (messagesError) throw new Error("support_messages_query_failed");
        const userIds = [...new Set((tickets || []).map(t => t.user_id))];
        const { data: authUsers, error: authUsersError } = await admin.auth.admin.listUsers({ page: 1, perPage: 1000 });
        if (authUsersError) throw new Error("support_users_query_failed");
        const emailById = new Map(authUsers.users.filter(u => userIds.includes(u.id)).map(u => [u.id, u.email || ""]));
        data = { tickets: (tickets || []).map(t => ({ ...t, user_email: emailById.get(t.user_id) || "", messages: (messages || []).filter(m => m.ticket_id === t.id) })) };
        break;
      }
      case "update_ticket": {
        const id = String(body.id || "");
        const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
        if (["open","in_progress","waiting_user","resolved","closed"].includes(String(body.status))) patch.status = body.status;
        if (["low","normal","high","urgent"].includes(String(body.priority))) patch.priority = body.priority;
        if (body.assigned_admin === null) patch.assigned_admin = null;
        else if (typeof body.assigned_admin === "string") {
          const { data: assignedRole, error: assignedRoleError } = await admin.rpc("get_platform_admin_role", { p_user_id: body.assigned_admin });
          if (assignedRoleError || !assignedRole) return json({ error: "assigned_user_is_not_admin" }, 400);
          patch.assigned_admin = body.assigned_admin;
        }
        if (patch.status === "resolved" || patch.status === "closed") patch.resolved_at = new Date().toISOString();
        const { data: ticket, error } = await admin.from("admin_support_tickets").update(patch).eq("id", id)
          .select("id,user_id,subject,status,priority,assigned_admin,updated_at,resolved_at").maybeSingle();
        if (error) throw new Error("ticket_update_failed");
        if (!ticket) return json({ error: "ticket_not_found" }, 404);
        data = { ticket };
        break;
      }
      case "reply_ticket": {
        const id = String(body.id || "");
        const message = String(body.message || "").trim();
        if (message.length < 1 || message.length > 8000) return json({ error: "invalid_ticket_message" }, 400);
        const { data: ticket, error: ticketError } = await admin.from("admin_support_tickets").select("id,user_id,subject").eq("id", id).maybeSingle();
        if (ticketError || !ticket) return json({ error: "ticket_not_found" }, 404);
        const { data: saved, error } = await admin.from("admin_support_messages").insert({
          ticket_id: id, author_user_id: authData.user.id, author_kind: "admin", message,
        }).select("id,ticket_id,message,created_at").single();
        if (error) throw new Error("ticket_reply_failed");
        const { error: ticketUpdateError } = await admin.from("admin_support_tickets")
          .update({ status: "waiting_user", updated_at: new Date().toISOString() }).eq("id", id);
        if (ticketUpdateError) throw new Error("ticket_status_update_failed");
        const { error: notificationError } = await admin.from("notifications").insert({
          user_id: ticket.user_id, category: "system", event_type: "support_reply",
          title: "Resposta do suporte", body: message.slice(0, 180),
          data: { ticket_id: id },
        });
        data = { message: saved, notification_created: !notificationError };
        break;
      }
      case "system": {
        const [users, tokens, pending, imports, systemEvents] = await Promise.all([
          admin.from("profiles").select("user_id", { count: "exact", head: true }),
          admin.from("device_push_tokens").select("id", { count: "exact", head: true }).eq("active", true),
          admin.from("notifications").select("id", { count: "exact", head: true }).is("push_sent_at", null).gte("created_at", new Date(Date.now()-48*3600000).toISOString()),
          admin.from("admin_financial_imports").select("id", { count: "exact", head: true }),
          admin.from("admin_system_events").select("id,severity,component,event_name,message,context,created_at").order("created_at", { ascending: false }).limit(20),
        ]);
        if (users.error || tokens.error || pending.error || imports.error || systemEvents.error) throw new Error("system_health_query_failed");
        data = {
          database: "healthy",
          registered_users: users.count ?? 0,
          active_push_devices: tokens.count ?? 0,
          notifications_waiting_or_without_device: pending.count ?? 0,
          financial_import_batches: imports.count ?? 0,
          recent_events: systemEvents.data || [],
          checked_at: new Date().toISOString(),
          note: "O painel verifica banco, dispositivos, fila de push e falhas de entrega registradas. Erros de execução do provedor e falhas do dispositivo são registrados quando a integração informa a ocorrência.",
        };
        break;
      }
      case "finance_imports": {
        const [importsResult, entriesResult, costsResult] = await Promise.all([
          admin.from("admin_financial_imports").select("*").order("imported_at", { ascending: false }).limit(100),
          admin.from("admin_financial_entries").select("currency_code,gross_minor,fee_minor,tax_minor,refund_minor,net_minor,transaction_date").limit(20000),
          admin.rpc("admin_list_cost_entries"),
        ]);
        if (importsResult.error || entriesResult.error || costsResult.error) throw new Error("finance_imports_query_failed");
        const allEntries = entriesResult.data || [];
        const allImports = importsResult.data || [];
        const costs = Array.isArray(costsResult.data) ? costsResult.data : [];
        const filter = ["month", "last_3_months", "year"].includes(String(body.period_filter || ""))
          ? String(body.period_filter) : "all";
        const today = new Date();
        const endDate = today.toISOString().slice(0, 10);
        let startDate: string | null = null;
        if (filter === "month") {
          startDate = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), 1)).toISOString().slice(0, 10);
        } else if (filter === "last_3_months") {
          startDate = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth() - 2, 1)).toISOString().slice(0, 10);
        } else if (filter === "year") {
          startDate = new Date(Date.UTC(today.getUTCFullYear(), 0, 1)).toISOString().slice(0, 10);
        }
        const entries = allEntries.filter(x => {
          if (filter === "all") return true;
          if (!x.transaction_date) return false;
          const date = String(x.transaction_date).slice(0, 10);
          return date >= String(startDate) && date <= endDate;
        });
        const imports = allImports.filter(x => {
          if (filter === "all") return true;
          const from = String(x.period_start || x.period_end || "");
          const to = String(x.period_end || x.period_start || "");
          return Boolean(from && to && from <= endDate && to >= String(startDate));
        });
        const sum = (key: string) => entries.filter(x => x.currency_code === "BRL").reduce((acc,x) => acc + Number(x[key] || 0), 0);
        const allDates = allImports.flatMap(x => [x.period_start, x.period_end]).filter(Boolean).sort();
        const periodStart = startDate || allDates[0] || null;
        const periodEnd = filter === "all" ? (allDates[allDates.length - 1] || null) : endDate;
        let periodMonths = 0;
        if (periodStart && periodEnd) {
          const startMonth = new Date(String(periodStart) + "T00:00:00Z");
          const endMonth = new Date(String(periodEnd) + "T00:00:00Z");
          periodMonths = Math.max(1, (endMonth.getUTCFullYear() - startMonth.getUTCFullYear()) * 12 + endMonth.getUTCMonth() - startMonth.getUTCMonth() + 1);
        }
        const periodCosts = periodMonths ? costs.filter(x => x.active === true).reduce((total, cost) => {
          const amount = Number(cost.amount_minor || 0);
          if (cost.recurrence === "monthly") return total + amount * periodMonths;
          if (cost.recurrence === "annual") return total + Math.round(amount * periodMonths / 12);
          if (cost.recurrence === "one_time" && cost.effective_on && periodStart && periodEnd &&
              String(cost.effective_on) >= String(periodStart) && String(cost.effective_on) <= String(periodEnd)) return total + amount;
          return total;
        }, 0) : 0;
        const net = sum("net_minor");
        const monthly = new Map<string, { gross_minor:number; fees_minor:number; taxes_minor:number; refunds_minor:number; net_minor:number }>();
        for (const entry of entries) {
          if (entry.currency_code !== "BRL" || !entry.transaction_date) continue;
          const month = String(entry.transaction_date).slice(0,7);
          if (!/^\\d{4}-\\d{2}$/.test(month)) continue;
          const bucket = monthly.get(month) || { gross_minor:0, fees_minor:0, taxes_minor:0, refunds_minor:0, net_minor:0 };
          bucket.gross_minor += Number(entry.gross_minor || 0);
          bucket.fees_minor += Number(entry.fee_minor || 0);
          bucket.taxes_minor += Number(entry.tax_minor || 0);
          bucket.refunds_minor += Number(entry.refund_minor || 0);
          bucket.net_minor += Number(entry.net_minor || 0);
          monthly.set(month,bucket);
        }
        const monthly_series = [...monthly.entries()].sort(([a],[b])=>a.localeCompare(b)).map(([month,values])=>{
          const monthCosts = costs.filter(cost => cost.active === true).reduce((total,cost)=>{
            const amount = Number(cost.amount_minor || 0);
            if (cost.recurrence === "monthly") return total + amount;
            if (cost.recurrence === "annual") return total + Math.round(amount / 12);
            if (cost.recurrence === "one_time" && cost.effective_on && String(cost.effective_on).slice(0,7) === month) return total + amount;
            return total;
          },0);
          return { month, ...values, operational_costs_minor:monthCosts, result_after_costs_minor:values.net_minor-monthCosts };
        });
        data = {
          imports,
          entries,
          period_filter: filter,
          period_start: periodStart,
          period_end: periodEnd,
          monthly_series,
          totals: {
            gross_minor: sum("gross_minor"), fees_minor: sum("fee_minor"),
            taxes_minor: sum("tax_minor"), refunds_minor: sum("refund_minor"),
            net_minor: net, operational_costs_minor: periodCosts, net_after_costs_minor: net - periodCosts,
          },
          costs,
          entries_count: entries.length,
          note: entries.length ? "Totais do relatório oficial em BRL no período selecionado. Custos mensais e anuais foram rateados pelo período; custos pontuais entram quando a data está dentro do período. Confirme o depósito bancário para fechar a conciliação." : "Nenhuma transação importada neste período. O preço do catálogo não é receita recebida.",
        };
        break;
      }
      case "save_finance_import": {
        const sourceFile = String(body.source_file || "").trim().slice(0,240);
        const reportType = String(body.report_type || "google_play_earnings");
        const rows = Array.isArray(body.rows) ? body.rows : [];
        if (!sourceFile || !["google_play_earnings","google_play_sales","manual"].includes(reportType) || rows.length < 1 || rows.length > 5000) {
          return json({ error: "invalid_finance_import" }, 400);
        }
        const { data: batch, error: batchError } = await admin.from("admin_financial_imports").insert({
          source_file: sourceFile, report_type: reportType,
          period_start: body.period_start || null, period_end: body.period_end || null,
          row_count: 0, imported_by: authData.user.id,
          notes: String(body.notes || "").slice(0,2000),
        }).select("id").single();
        if (batchError) throw new Error("finance_import_batch_failed");
        const normalized = [];
        for (const row of rows) {
          if (!row || typeof row !== "object") continue;
          const currency = String(row.currency_code || "BRL").toUpperCase();
          if (!/^[A-Z]{3}$/.test(currency)) continue;
          const clean = {
            transaction_date: row.transaction_date ? String(row.transaction_date).slice(0,10) : null,
            order_id: String(row.order_id || "").slice(0,200) || null,
            product_id: String(row.product_id || "").slice(0,200) || null,
            description: String(row.description || "").slice(0,500) || null,
            currency_code: currency,
            gross_minor: Number.isSafeInteger(Number(row.gross_minor)) ? Number(row.gross_minor) : 0,
            fee_minor: Number.isSafeInteger(Number(row.fee_minor)) ? Number(row.fee_minor) : 0,
            tax_minor: Number.isSafeInteger(Number(row.tax_minor)) ? Number(row.tax_minor) : 0,
            refund_minor: Number.isSafeInteger(Number(row.refund_minor)) ? Number(row.refund_minor) : 0,
            net_minor: Number.isSafeInteger(Number(row.net_minor)) ? Number(row.net_minor) : 0,
            original_data: row.original_data && typeof row.original_data === "object" ? row.original_data : {},
          };
          const rowHash = await sha256(JSON.stringify(clean));
          normalized.push({ import_id: batch.id, row_hash: rowHash, ...clean });
        }
        if (!normalized.length) { await admin.from("admin_financial_imports").delete().eq("id", batch.id); throw new Error("finance_import_empty_after_validation"); }
        let insertedCount = 0;
        for (let i=0;i<normalized.length;i+=250) {
          const { data: inserted, error } = await admin.from("admin_financial_entries")
            .upsert(normalized.slice(i,i+250), { onConflict: "row_hash", ignoreDuplicates: true })
            .select("id");
          if (error) { await admin.from("admin_financial_imports").delete().eq("id", batch.id); throw new Error("finance_import_rows_failed"); }
          insertedCount += inserted?.length || 0;
        }
        const { error: countError } = await admin.from("admin_financial_imports").update({ row_count: insertedCount }).eq("id", batch.id);
        if (countError) throw new Error("finance_import_count_update_failed");
        data = { import_id: batch.id, rows_imported: insertedCount, duplicate_rows_skipped: normalized.length - insertedCount, status: "imported" };
        break;
      }
      case "settings": {
        const { data: settings, error } = await admin.from("admin_settings").select("setting_key,setting_value,description,updated_at").order("setting_key");
        if (error) throw new Error("settings_query_failed");
        data = { settings: (settings || []).filter(x => !/(secret|token|password|credential|api.?key)/i.test(x.setting_key)) };
        break;
      }
      case "save_setting": {
        if (role !== "owner") return json({ error: "owner_required" }, 403);
        const key = String(body.setting_key || "");
        if (!/^[a-z][a-z0-9_.-]{1,79}$/.test(key) || /(secret|token|password|credential|api.?key)/i.test(key)) return json({ error: "invalid_setting_key" }, 400);
        const { data: setting, error } = await admin.from("admin_settings").upsert({
          setting_key: key, setting_value: body.setting_value ?? null,
          description: String(body.description || "").slice(0,500),
          updated_by: authData.user.id, updated_at: new Date().toISOString(),
        }).select("setting_key,setting_value,description,updated_at").single();
        if (error) throw new Error("setting_save_failed");
        data = { setting };
        break;
      }
    }

    const auditTypes: Record<string,string> = {
      save_campaign: "notification_campaign", send_campaign: "notification_campaign",
      cancel_campaign: "notification_campaign", update_ticket: "support_ticket",
      reply_ticket: "support_ticket", save_finance_import: "finance_import", save_setting: "setting",
    };
    let auditRecorded: boolean | null = null;
    if (auditTypes[action]) {
      const resultData = data as Record<string, any>;
      const resourceId = resultData?.campaign?.id || resultData?.ticket?.id ||
        resultData?.message?.ticket_id || resultData?.import_id || resultData?.setting?.setting_key || null;
      const details: Record<string, unknown> = {};
      if (action === "save_campaign") details.audience = body.audience;
      if (action === "update_ticket") { details.status = body.status || null; details.priority = body.priority || null; }
      if (action === "save_finance_import") {
        details.rows_imported = resultData?.rows_imported || 0;
        details.duplicate_rows_skipped = resultData?.duplicate_rows_skipped || 0;
      }
      if (action === "save_setting") details.setting_key = body.setting_key;
      const { error: operationAuditError } = await admin.from("admin_operations_audit").insert({
        actor_user_id: authData.user.id, actor_role: String(role), action,
        resource_type: auditTypes[action], resource_id: resourceId, details,
      });
      auditRecorded = !operationAuditError;
      if (operationAuditError) {
        await admin.from("admin_system_events").insert({
          severity: "error", component: "admin_audit", event_name: "admin_operation_audit_failed",
          message: "Não foi possível gravar a trilha de auditoria de uma operação administrativa.",
          context: { action },
        });
      }
    }
    await admin.rpc("record_platform_admin_access", { p_user_id: authData.user.id });
    return json({ action, data, audit_recorded: auditRecorded });
  } catch (error) {
    console.error("Admin operations failed", error instanceof Error ? error.message : "unknown_error");
    if (adminClient) {
      try {
        await adminClient.from("admin_system_events").insert({
          severity: "error", component: "admin_api", event_name: "admin_operations_failed",
          message: "Falha ao processar uma operação administrativa.", context: { action: actionForLog },
        });
      } catch (_) { }
    }
    return json({ error: "admin_operations_unavailable" }, 500);
  }
});
