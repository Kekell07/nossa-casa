import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { Buffer } from "node:buffer";
import { createPublicKey, verify as verifySignature } from "node:crypto";
const API="https://sandbox.api.pagseguro.com";
let keyCache:string|null=null, keyAt=0;
const out=(v:any,s=200)=>new Response(JSON.stringify(v),{status:s,headers:{"Content-Type":"application/json"}});
async function publicKey(token:string){
 if(keyCache&&Date.now()-keyAt<21600000)return keyCache;
 const r=await fetch(API+"/public-keys?type=webhook",{headers:{Authorization:"Bearer "+token,Accept:"application/json"}});
 if(!r.ok)throw new Error("public_key_unavailable");
 const j=await r.json(); if(!j.public_key)throw new Error("public_key_invalid");
 keyCache=j.public_key;keyAt=Date.now();return keyCache;
}
function valid(raw:string,header:string|null,b64:string){
 if(!header)return false;
 const pk=createPublicKey({key:Buffer.from(b64,"base64"),format:"der",type:"spki"});
 return header.split(",").map(x=>x.trim()).filter(Boolean).some(sig=>{
  try{return verifySignature("sha256",Buffer.from(raw,"utf8"),pk,Buffer.from(sig,"base64"));}catch{return false;}
 });
}
Deno.serve(async(req:Request)=>{
 if(req.method!=="POST")return out({error:"method_not_allowed"},405);
 try{
  const token=Deno.env.get("PAGBANK_ACCESS_TOKEN")||"";
  const url=Deno.env.get("SUPABASE_URL")||"";
  const secrets=JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")||"{}");
  const service=secrets.default||Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")||"";
  if(!token||!url||!service)return out({error:"configuration_missing"},503);
  const raw=await req.text();
  if(!valid(raw,req.headers.get("x-payload-signature"),await publicKey(token)))return out({error:"invalid_signature"},401);
  const event=JSON.parse(raw);
  const orderId=String(event.id||"");
  if(!orderId.startsWith("ORDE_")||(req.headers.get("x-product-id")&&req.headers.get("x-product-id")!==orderId)||(req.headers.get("x-product-origin")&&req.headers.get("x-product-origin")!=="ORDER"))return out({error:"invalid_order_event"},400);
  const verifiedResponse=await fetch(API+"/orders/"+encodeURIComponent(orderId),{headers:{Authorization:"Bearer "+token,Accept:"application/json"}});
  if(!verifiedResponse.ok)return out({error:"provider_lookup_failed"},502);
  const order=await verifiedResponse.json();
  if(order.id!==orderId||typeof order.reference_id!=="string"||!order.reference_id.startsWith("NC-"))return out({received:true,ignored:true},200);
  const attemptId=order.reference_id.slice(3);
  if(!/^[0-9a-f-]{36}$/i.test(attemptId))return out({error:"invalid_reference"},400);
  const admin=createClient(url,service,{auth:{persistSession:false,autoRefreshToken:false}});
  const {data:attempt,error:attemptError}=await admin.from("payment_attempts").select("id,product_id,provider_order_id,provider_reference_id").eq("id",attemptId).eq("store","web_pix").maybeSingle();
  if(attemptError)throw new Error("payment_attempt_lookup_failed");
  if(!attempt||attempt.provider_order_id!==orderId||attempt.provider_reference_id!==order.reference_id)return out({error:"attempt_not_found"},503);
  const charges=Array.isArray(order.charges)?order.charges:[];
  const charge=charges.find((c:any)=>c.status==="PAID"&&c.payment_method?.type==="PIX");
  if(!charge)return out({received:true,payment_status:charges[0]?.status||"UNKNOWN"},200);
  const {data:product,error:productError}=await admin.from("store_products").select("amount_minor,currency,active,store").eq("id",attempt.product_id).maybeSingle();
  if(productError||!product||!product.active||product.store!=="web_pix"||Number(charge.amount?.value)!==Number(product.amount_minor)||charge.amount?.currency!=="BRL"||Number(charge.amount?.summary?.paid??charge.amount?.value)!==Number(product.amount_minor)){
   console.error("paid amount mismatch");return out({error:"paid_amount_mismatch"},422);
  }
  const {data:result,error:rpcError}=await admin.rpc("confirm_nossa_casa_pix_payment",{
   p_payment_attempt_id:attempt.id,p_provider_order_id:orderId,p_provider_charge_id:charge.id,
   p_provider_event_id:orderId+":"+charge.id+":PAID",p_event_type:"ORDER_PAID"
  });
  if(rpcError){console.error("payment confirmation RPC failed",rpcError.message);return out({error:"confirmation_retry"},500);}
  return out({received:true,result});
 }catch(e){console.error("webhook error",e instanceof Error?e.message:"unknown");return out({error:"webhook_processing_failed"},500);}
});