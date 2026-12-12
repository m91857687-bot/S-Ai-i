interface Ai { run(model: string, payload: any): Promise<any>; }
interface Env { AI:Ai; INTERNAL_TOKEN:string; }
const MODEL="@cf/meta/llama-4-scout-17b-16e-instruct";
export default {async fetch(request:Request,env:Env){if(!(await verifyInternal(request,env)))return bad(403,"Forbidden"); if(request.method!=="POST")return bad(405,"Method not allowed"); try{const b=await request.json() as any; const imgs=(b.attachments??[]).filter((a:any)=>a.kind==="IMAGE"); const outputs=[]; for(const img of imgs){const r=await env.AI.run(MODEL as any,{messages:[{role:"user",content:[{type:"text",text:String(b.instruction??b.userMessage??"Analyze this image")},{type:"image_url",image_url:{url:`data:${img.mimeType||"image/jpeg"};base64,${img.base64Data}`}}]}]}); outputs.push(extract(r));} return ok({success:true,text:outputs.join("\n\n")});}catch(e){return bad(500,e instanceof Error?e.message:"Vision error")}}};
function unauthorized(): Response { return new Response(JSON.stringify({success:false,error:"Unauthorized"}), {status:401,headers:{"content-type":"application/json"}}); }

function ok(data: unknown): Response { return new Response(JSON.stringify(data), {status:200,headers:{"content-type":"application/json"}}); }
function bad(status:number,error:string): Response { return new Response(JSON.stringify({success:false,error}), {status,headers:{"content-type":"application/json"}}); }

async function verifyInternal(request: Request, env: {INTERNAL_TOKEN:string}): Promise<boolean> {
  return Boolean(env.INTERNAL_TOKEN) && request.headers.get("x-sai-internal-token") === env.INTERNAL_TOKEN;
}

function extract(x:any){return String(x?.response??x?.text??x?.result?.response??x?.result?.text??"")}
