import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
const API = "https://sandbox.api.pagseguro.com";
const headers = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type","Access-Control-Allow-Methods":"POST, OPTIONS","Content-Type":"application/json"};
const out=(v:any,s=200)=>new Response(JSON.stringify(v),{status:s,headers});
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS") return new Response("ok",{headers});
 if(req.method!=="POST") return out({error:"method_not_allowed"},405);
 try {
  const url=Deno.env.get("SUPABASE_URL")||"";
  const pub=JSON.parse(Deno.env.get("SUPABASE_PUBLISHABLE_KEYS")||"{}").default||Deno.env.get("SUPABASE_ANON_KEY")||"";
  const sec=JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")||"{}").default||Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")||"";
  const token=Deno.env.get("PAGBANK_ACCESS_TOKEN")||"";
  if(!url||!pub||!sec||!token) return out({error:"provider_not_configured"},503);
  const jwt=(req.headers.get("Authorization")||"").replace(/^Bearer\s+/i,"");
  if(!jwt) return out({error:"authentication_required"},401);
  const userClient=createClient(url,pub,{global:{headers:{Authorization:"Bearer "+jwt}},auth:{persistSession:false,autoRefreshToken:false}});
  const authResult=await userClient.auth.getUser(jwt);
  const authenticatedUser=authResult.data?.user;
  if(authResult.error||!authenticatedUser?.email) return out({error:"invalid_session"},401);
  const admin=createClient(url,sec,{auth:{persistSession:false,autoRefreshToken:false}});
  const b=await req.json();
  const householdId=String(b.household_id||"");
  const productId=String(b.product_id||"");
  const name=String(b.customer_name||"").trim();
  const doc=String(b.document||"").replace(/\D/g,"");
  const idem=String(b.idempotency_key||"");
  if(!/^[0-9a-f-]{36}$/i.test(householdId)||!/^[0-9a-f-]{36}$/i.test(idem)||!productId||name.length<3||!(doc.length===11||doc.length===14)) return out({error:"invalid_checkout_data"},400);
  const {data:member}=await admin.from("household_members").select("role,status").eq("household_id",householdId).eq("user_id",authenticatedUser.id).maybeSingle();
  if(!member||member.role!=="admin"||member.status!=="active") return out({error:"household_admin_required"},403);
  const {data:house}=await admin.from("households").select("id,plan_code").eq("id",householdId).maybeSingle();
  const {data:p}=await admin.from("store_products").select("id,plan_code,store,active,product_kind,seats_included,amount_minor,currency").eq("id",productId).maybeSingle();
  if(!house||!p||!p.active||p.store!=="web_pix"||!p.amount_minor||p.currency!=="BRL") return out({error:"product_unavailable"},404);
  if(p.product_kind==="seat_addon"&&house.plan_code==="individual") return out({error:"shared_plan_required"},409);
  if(p.product_kind==="plan"&&p.plan_code===house.plan_code) return out({error:"plan_already_active"},409);
  if(p.product_kind==="plan"&&house.plan_code==="familia"&&p.plan_code==="casal") return out({error:"plan_downgrade_not_allowed"},409);
  const {data:old}=await admin.from("payment_attempts").select("id,user_id,household_id,product_id,status,provider_order_id,provider_charge_id,pix_copy_paste,pix_qr_code_png_base64,expires_at").eq("idempotency_key",idem).maybeSingle();
  let retryAttemptId:string|null=null;
  if(old){
   if(old.user_id!==authenticatedUser.id||old.household_id!==householdId||old.product_id!==productId) return out({error:"idempotency_conflict"},409);
   if(old.provider_order_id&&old.pix_copy_paste) return out({payment_attempt_id:old.id,order_id:old.provider_order_id,charge_id:old.provider_charge_id,pix_copy_paste:old.pix_copy_paste,qr_code_png_base64:old.pix_qr_code_png_base64,expires_at:old.expires_at,status:old.status,environment:"sandbox"});
   // A provider rejection is a definitive failed attempt. Allow a safe retry using the same idempotency key.
   if(old.status==="rejected"&&!old.provider_order_id){
    const {data:retry,error:retryErr}=await admin.from("payment_attempts").update({status:"pending",updated_at:new Date().toISOString()})
     .eq("id",old.id).eq("status","rejected").is("provider_order_id",null).select("id").maybeSingle();
    if(retryErr||!retry) return out({error:"payment_processing"},409);
    retryAttemptId=retry.id;
   } else {
    return out({error:"payment_processing"},409);
   }
  }
  let pending:any=null;
  if(!retryAttemptId){
   const {data:pendingAttempt,error:pendingLookupError}=await admin.from("payment_attempts")
    .select("id,user_id,household_id,product_id,status,provider_order_id,provider_charge_id,pix_copy_paste,pix_qr_code_png_base64,expires_at")
    .eq("user_id",authenticatedUser.id).eq("household_id",householdId).eq("product_id",productId)
    .eq("store","web_pix").eq("status","pending").gt("expires_at",new Date().toISOString())
    .not("provider_order_id","is",null).order("created_at",{ascending:false}).limit(1).maybeSingle();
   if(pendingLookupError) throw new Error("pending_payment_lookup_failed");
   pending=pendingAttempt;
  }
  if(pending?.provider_order_id&&pending.pix_copy_paste) return out({
   payment_attempt_id:pending.id,order_id:pending.provider_order_id,charge_id:pending.provider_charge_id,
   pix_copy_paste:pending.pix_copy_paste,qr_code_png_base64:pending.pix_qr_code_png_base64,
   expires_at:pending.expires_at,status:pending.status,environment:"sandbox"
  });
  let attempt:any=retryAttemptId?{id:retryAttemptId}:null;
  if(!attempt){
   const {data:createdAttempt,error:insErr}=await admin.from("payment_attempts").insert({user_id:authenticatedUser.id,household_id:householdId,store:"web_pix",product_id:productId,status:"pending",idempotency_key:idem}).select("id").single();
   if(insErr||!createdAttempt) return out({error:"payment_attempt_failed"},500);
   attempt=createdAttempt;
  }
  const reference="NC-"+attempt.id;
  const expiration=new Date(Date.now()+30*60*1000).toISOString();
  const label=p.product_kind==="seat_addon"?"Integrante adicional - Nossa Casa":p.plan_code==="familia"?"Plano Família - Nossa Casa":"Plano Casal - Nossa Casa";
  const orderBody={reference_id:reference,customer:{name,email:authenticatedUser.email,tax_id:doc},items:[{reference_id:p.id,name:label,quantity:1,unit_amount:p.amount_minor}],charges:[{reference_id:reference,description:label,amount:{value:p.amount_minor,currency:"BRL"},payment_method:{type:"PIX",pix:{expiration_date:expiration}}}],notification_urls:[url+"/functions/v1/nossa-casa-pagbank-webhook"]};
  const response=await fetch(API+"/orders",{method:"POST",headers:{Authorization:"Bearer "+token,Accept:"application/json","Content-Type":"application/json"},body:JSON.stringify(orderBody)});
  const order=await response.json().catch(()=>({}));
  if(!response.ok){
   const providerErrors=Array.isArray(order.error_messages)?order.error_messages.slice(0,4).map((item:any)=>({
    code:String(item.code||item.error||"").slice(0,80),
    description:String(item.description||item.message||"").slice(0,240),
    parameter:String(item.parameter_name||"").slice(0,80)
   })):[];
   console.error("PagBank Sandbox rejected order",JSON.stringify({status:response.status,errors:providerErrors}));
   await admin.from("payment_attempts").update({status:"rejected",updated_at:new Date().toISOString()}).eq("id",attempt.id);
   return out({error:"pagbank_order_failed",provider_status:response.status,provider_errors:providerErrors},502);
  }
  const charge=Array.isArray(order.charges)?order.charges[0]:null;
  const pix=charge?.qr_code?.text;
  if(!order.id||order.reference_id!==reference||!charge?.id||!pix||Number(charge.amount?.value)!==Number(p.amount_minor)||charge.amount?.currency!=="BRL"||charge.payment_method?.type!=="PIX"){
   await admin.from("payment_attempts").update({status:"review_required"}).eq("id",attempt.id);
   return out({error:"invalid_provider_response"},502);
  }
  const {error:saveErr}=await admin.from("payment_attempts").update({provider_order_id:order.id,provider_charge_id:charge.id,provider_reference_id:reference,pix_copy_paste:pix,expires_at:charge.payment_method?.pix?.expiration_date||expiration,updated_at:new Date().toISOString()}).eq("id",attempt.id);
  if(saveErr){await admin.from("payment_attempts").update({status:"review_required"}).eq("id",attempt.id);return out({error:"order_save_failed"},500);}
  return out({payment_attempt_id:attempt.id,order_id:order.id,charge_id:charge.id,pix_copy_paste:pix,expires_at:charge.payment_method?.pix?.expiration_date||expiration,status:charge.status||"WAITING",environment:"sandbox"});
 } catch(e){console.error("create pix error",e instanceof Error?JSON.stringify({message:e.message,stack:e.stack}):"unknown");return out({error:"internal_error"},500);}
});