import { Buffer } from "buffer";
import { NextRequest, NextResponse } from "./next-server";
import { GET as state } from "../app/api/sleep-app/state/route";
import { POST as plan } from "../app/api/sleep-app/plan/route";
import { POST as winddown } from "../app/api/sleep-app/winddown/route";
import { POST as settings } from "../app/api/sleep-app/settings/route";
import { POST as ddl } from "../app/api/sleep-app/ddl/route";
import { POST as importDdl } from "../app/api/sleep-app/ddl/import/route";
import { POST as ingest } from "../app/api/sleep-app/wearables/ingest/route";
import { POST as push } from "../app/api/sleep-app/push/test/route";
import { GET as alarm } from "../app/api/sleep-app/push/alarm.ics/route";
import { refreshLocalState } from "./store";

(window as any).Buffer = Buffer;
type Pending = { resolve: (value: Response) => void; reject: (error: Error) => void; timer: number };
const requests = new Map<string, Pending>();
const handlers: Record<string, (request: NextRequest) => Promise<Response>> = {
  "GET /api/sleep-app/state": state, "POST /api/sleep-app/plan": plan,
  "POST /api/sleep-app/winddown": winddown, "POST /api/sleep-app/settings": settings,
  "POST /api/sleep-app/ddl": ddl, "POST /api/sleep-app/ddl/import": importDdl,
  "POST /api/sleep-app/wearables/ingest": ingest, "POST /api/sleep-app/push/test": push,
  "GET /api/sleep-app/push/alarm.ics": alarm,
};
let transaction = Promise.resolve();
const browserFetch = window.fetch.bind(window);
(window as any).WananResult = (identifier: string, value: {status?: number; headers?: Record<string,string>;body?: string;error?: string}) => {
  const item = requests.get(identifier);
  if(!item) return;
  requests.delete(identifier);clearTimeout(item.timer);
  if(value.error) item.reject(new Error(value.error));
  else item.resolve(new Response(value.status===204||value.status===304?null:value.body||"", {status:value.status||200,headers:value.headers}));
};

window.fetch = async (input: RequestInfo | URL, options?: RequestInit) => {
  const request = new NextRequest(new URL(typeof input === "string" || input instanceof URL ? String(input) : input.url, location.href),options);
  const url = new URL(request.url);
  if(url.origin===location.origin && url.pathname.startsWith("/api/sleep-app/")) {
    const handler=handlers[request.method+" "+url.pathname];
    if(!handler) return NextResponse.json({ok:false,error:"该入口在此安装包内暂不可用。"},{status:404});
    const result=transaction.then(async()=>{
      try {refreshLocalState();return await handler(request);}
      catch(error){return NextResponse.json({ok:false,error:error instanceof Error?error.message:"操作未完成，请再试一次。"},{status:400});}
    });
    transaction=result.then(()=>{},()=>{});
    return result;
  }
  throw new Error("浏览器版本只支持本地文件");
};
