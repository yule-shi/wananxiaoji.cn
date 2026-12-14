import {build} from "esbuild";
import {readFileSync,writeFileSync,mkdirSync} from "node:fs";
import {execFileSync} from "node:child_process";
import path from "node:path";
const root=process.cwd(), output=path.resolve(root,"./dist");
mkdirSync(output,{recursive:true});
await build({
  entryPoints:["src/native/entry.tsx"],bundle:true,platform:"browser",format:"iife",target:["safari15","chrome93"],
  outfile:output+"/app.js",minify:true,legalComments:"eof",jsx:"automatic",
  alias:{"@":path.resolve("src"),"next/server":path.resolve("src/native/next-server.ts"),"node:crypto":path.resolve("src/native/crypto.ts"),
    "@/lib/visitor":path.resolve("src/native/visitor.ts"),"@/lib/sleep-app/store":path.resolve("src/native/store.ts")},
  define:{"process.env.CANVAS_API_BASE_URL":"undefined","process.env.NODE_ENV":'"production"'}
});
execFileSync(process.execPath,["node_modules/@tailwindcss/cli/dist/index.mjs","-i","src/style.css","-o",output+"/app.css","--minify"],{stdio:"inherit"});
writeFileSync(output+"/index.html",`<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; manifest-src 'self'; img-src 'self' data:; connect-src 'self'; base-uri 'none'; form-action 'none'"><meta name="theme-color" content="#faf9f6"><meta name="apple-mobile-web-app-capable" content="yes"><link rel="apple-touch-icon" href="/icon.png"><link rel="icon" href="/icon.png"><link rel="manifest" href="/app.webmanifest"><title>晚安小记</title><link rel="stylesheet" href="/app.css"><script defer src="/app.js"></script></head><body><div id="app"></div></body></html>`);
console.log("Bundled original sleep app and daily API logic",readFileSync(output+"/app.js").length,"bytes");

import {copyFileSync} from "node:fs";
for (const asset of ["icon.png","app.webmanifest"]) copyFileSync("public/"+asset,"dist/"+asset);
