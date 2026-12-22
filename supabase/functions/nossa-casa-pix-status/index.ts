import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
const API="https://sandbox.api.pagseguro.com";
const headers={"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type","Access-Control-Allow-Methods":"POST, OPTIONS","Content-Type":"application/json"};
const out=(v:any,s=200)=>new Response(JSON.stringify(v),{status:s,headers});
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS")return new Response("ok",{headers});
 if(req.method!=="POST")return out({error:"method_not_allowed"},405);
 try{
  const url=Deno.env.get("SUPABASE_URL")||"";
  const pub=JSON.parse(Deno.env.get("SUPABASE_PUBLISHABLE_KEYS")||"{}").default||Deno.env.get("SUPABASE_ANON_KEY")||"";
  const sec=JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")||"{}").default||Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")||"";
  const token=Deno.env.get("PAGBANK_ACCESS_TOKEN")||"";
  if(!url||!pub||!sec||!token)return out({error:"provider_not_configured"},503);
  const jwt=(req.headers.get("Authorization")||"").replace(/^Bearer\s+/i,"");
  if(!jwt)return out({error:"authentication_required"},401);
  const userClient=createClient(url,pub,{global:{headers:{Authorization:"Bearer "+jwt}},auth:{persistSession:false,autoRefreshToken:false}});
  const {data:userData,error:userError}=await userClient.auth.getUser(jwt);
  if(userError||!userData.user)return out({error:"invalid_session"},401);
  const body=await req.json();
  const id=String(body.payment_attempt_id||"");
  if(!/^[0-9a-f-]{36}$/i.test(id))return out({error:"invalid_payment_attempt"},400);
  const admin=createClient(url,sec,{auth:{persistSession:false,autoRefreshToken:false}});
  const {data:attempt,error}=await admin.from("payment_attempts").select("id,user_id,product_id,status,provider_order_id,provider_reference_id,expires_at").eq("id",id).maybeSingle();
  if(error||!attempt||attempt.user_id!==userData.user.id)return out({error:"payment_not_found"},404);
  if(attempt.status!=="pending"||!attempt.provider_order_id)return out({status:attempt.status,expires_at:attempt.expires_at});
  const res=await fetch(API+"/orders/"+encodeURIComponent(attempt.provider_order_id),{headers:{Authorization:"Bearer "+token,Accept:"application/json"}});
  if(!res.ok)return out({error:"provider_lookup_failed"},502);
  const order=await res.json();
  if(order.id!==attempt.provider_order_id||order.reference_id!==attempt.provider_reference_id)return out({error:"provider_reference_mismatch"},409);
  const charges=Array.isArray(order.charges)?order.charges:[];
  const charge=charges.find((c:any)=>c.status==="PAID"&&c.payment_method?.type==="PIX");
  if(!charge)return out({status:attempt.status,provider_status:charges[0]?.status||"WAITING",expires_at:attempt.expires_at});
  const {data:product}=await admin.from("store_products").select("amount_minor,currency,active,store").eq("id",attempt.product_id).maybeSingle();
  if(!product||!product.active||product.store!=="web_pix"||Number(charge.amount?.value)!==Number(product.amount_minor)||charge.amount?.currency!=="BRL"||Number(charge.amount?.summary?.paid??charge.amount?.value)!==Number(product.amount_minor))return out({error:"paid_amount_mismatch"},422);
  const {data:result,error:rpcError}=await admin.rpc("confirm_nossa_casa_pix_payment",{p_payment_attempt_id:attempt.id,p_provider_order_id:order.id,p_provider_charge_id:charge.id,p_provider_event_id:order.id+":"+charge.id+":PAID",p_event_type:"ORDER_PAID"});
  if(rpcError){console.error("payment status confirmation failed",rpcError.message);return out({error:"confirmation_retry"},500);}
  return out({status:"approved",result,expires_at:attempt.expires_at});
 }catch(e){console.error("pix status error",e instanceof Error?e.message:"unknown");return out({error:"internal_error"},500);}
});