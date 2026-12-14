import "./runtime";
import React from "react";
import {createRoot} from "react-dom/client";
import {SleepAppShell} from "@/components/sleep-app/QuietApp";
import {getSleepAppState} from "./store";
import {DEFAULT_USER_ID} from "./visitor";

async function start(){
  const state=await getSleepAppState(DEFAULT_USER_ID);
  const today=state.tonightPlan.date;
  const lastSplash=localStorage.getItem("wanan_splash");
  const showSplash=lastSplash!==today;
  if(showSplash)localStorage.setItem("wanan_splash",today);
  createRoot(document.getElementById("app")!).render(<SleepAppShell initialState={state} initialShowSplash={showSplash}/>);
}
start().catch(()=>{document.getElementById("app")!.textContent="无法保存记录。请用系统浏览器打开，并允许网站使用本地存储。";});
