let browserTools;
try { browserTools=require("playwright"); } catch { browserTools=require("/opt/codex/cua_node/lib/node_modules/playwright"); }
const {chromium}=browserTools;
const fs=require("node:fs");
const path=require("node:path");
const assert=require("node:assert/strict");
const assets=path.resolve(__dirname,"../android/assets/app");
(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME_BIN,args:["--no-sandbox"]});
  try{
    const context=await browser.newContext({viewport:{width:393,height:849},timezoneId:"Asia/Shanghai",userAgent:"Mozilla/5.0 WananXiaojiAndroid/1.8.0-cn"});
    const p=await context.newPage(),errors=[],outgoing=[];
    p.on("pageerror",error=>errors.push(error.message));
    await p.route("**/*",route=>{
      const url=new URL(route.request().url()),file=url.pathname==="/sleep"?"index.html":url.pathname.slice(1);
      if(url.origin!=="https://appassets.androidplatform.net"){outgoing.push(url.href);return route.abort();}
      const types={"index.html":"text/html","app.js":"text/javascript","app.css":"text/css"};
      if(!Object.hasOwn(types,file))return route.fulfill({status:404,body:""});
      return route.fulfill({contentType:types[file],body:fs.readFileSync(path.join(assets,file))});
    });
    await p.addInitScript(()=>{
      window.nativeCalls=[];
      const key="fixture-state";
      window.WananNative={
        usageGranted:()=>window.granted!==false,usageSettings:()=>nativeCalls.push("usage"),winddownResult:(a,b)=>{nativeCalls.push([a,b]);return window.verdict??1},
        loadState:()=>localStorage.getItem(key)||"",
        saveState:(data,expected)=>{
          if((localStorage.getItem(key)||"")!==expected)return false;
          localStorage.setItem(key,data);return true;
        },
        cloudSummary:()=>"本机记录 · 云端尚未连接",
        openCampusSource:(source)=>nativeCalls.push({source}),
        reviewImportedItem:(id,payload)=>{
          const data=JSON.parse(localStorage.getItem(key)),patch=JSON.parse(payload),item=[...(data.campusEvents||[]),...data.ddlItems].find(i=>i.id===id);
          if(!item||patch.reviewSource!==item.reviewSource)return '来源刚有更新，请重新核对。';
          Object.assign(item,patch,{reviewedSource:item.reviewSource,reviewedAt:new Date().toISOString(),timeConfirmed:true,status:'active',userConfirmed:true});
          localStorage.setItem(key,JSON.stringify(data));return '';
        },
        openSupport:()=>nativeCalls.push("support"),
        supportHome:()=>JSON.stringify(window.sampleTip||{}),
        scheduleSupport:(id,clock,date)=>{
          const data=JSON.parse(WananNative.loadState()),item=data.ddlItems.find(v=>v.id===id);
          if(!item)return "事项已变化";
          item.scheduledAt=clock?new Date(date+'T'+clock+':00+08:00').toISOString():undefined;
          item.scheduledToday=true;item.scheduledForDate=date;
          localStorage.setItem(key,JSON.stringify(data));window.sampleTip={};window.WananRecordsChanged();return "";
        },
        openTodoSources:()=>nativeCalls.push("todo-sources"),
        openCampusConnections:()=>nativeCalls.push("campus"),
        configureCampusTerm:()=>nativeCalls.push("term"),
        changeCampusItem:(id,action)=>{
          nativeCalls.push({campusId:id,action});
          const value=JSON.parse(localStorage.getItem(key));
          const item=(value.campusEvents||[]).find(i=>i.id===id);
          if(action==="clear_completed"){for(const i of value.campusEvents||[])if(i.completed)i.hidden=true;}
          else if(!item)return false;
          if(item){
            if(action==="toggle"){item.completed=!item.completed;item.completedAt=item.completed?new Date().toISOString():null;}
            if(action==="delete")item.hidden=true;
            if(action==="schedule_today"){item.scheduledToday=!item.scheduledToday;item.scheduledForDate=new Intl.DateTimeFormat("en-CA",{timeZone:"Asia/Shanghai"}).format(new Date());}
          }
          localStorage.setItem(key,JSON.stringify(value));return true;
        },
        updateCampusEvent:(id,confirm)=>{
          const value=JSON.parse(localStorage.getItem(key)),item=value.campusEvents.find(i=>i.id===id);
          if(confirm){item.status="active";item.userConfirmed=true;}else item.userMuted=!item.userMuted;
          localStorage.setItem(key,JSON.stringify(value));window.WananRecordsChanged();return true;
        },
        openHealthArchive:()=>nativeCalls.push("history"),
        openXiaomi:()=>nativeCalls.push("xiaomi"),
        openCloud:()=>nativeCalls.push("cloud"),
        openNotifications:()=>nativeCalls.push("notifications"),
        addAgendaWidget:()=>nativeCalls.push("widget"),
        takeOpenPage:()=>{const v=window.nativeOpenPage||"";window.nativeOpenPage="";return v;},
        exportFile:()=>nativeCalls.push("export"),
        request:(id,url,method,headers,body)=>{
          nativeCalls.push({url,method});
          setTimeout(()=>window.WananResult(id,{status:200,headers:{"Content-Type":"text/calendar"},body:"BEGIN:VCALENDAR\r\nVERSION:2.0\r\nEND:VCALENDAR\r\n"}),0);
        }
      };
    });

    p.setDefaultTimeout(2300);
    const get=t=>p.getByText(t,{exact:!["给自己留点时间","放下没做完的事"].includes(t)}).first(), click=t=>get(t).click();
    const state=()=>p.evaluate(()=>JSON.parse(WananNative.loadState()));
    const at=async t=>p.clock.setFixedTime(new Date("2026-12-"+t+"+08:00"));
    const shot=async tag=>{
      await p.waitForTimeout(130);
      await p.screenshot({path:"../"+tag+"180.png",fullPage:true});
      assert.equal(await p.evaluate(()=>document.body.scrollWidth<=window.innerWidth),true,tag);
    };
    try{
    await at("13T23:05:23");
    await p.goto("https://appassets.androidplatform.net/sleep?client=android-apk");
    await get("给自己留点时间").waitFor();await shot("first");await click("给自己留点时间");await shot("setup");
    await click("进入今晚");await get("开始收尾").waitFor();await shot("home");
    assert.equal((await state()).calendarDays.length,0);
    assert.equal(await get("小米运动健康").count(),0);
    await click("编辑");await p.locator("input").first().fill("再听一会儿歌");await click("保存");
    await click("给明天留个小礼物");await click("早餐时听一首喜欢的歌");await click("保存");await click("开始收尾");
    await click("记下收尾时间");await get("晚安，明早见").waitFor();await shot("night");
    assert.equal(await p.locator("button").count(),1);
    await at("14T06:50:15");await p.reload();await click("我起床了");
    await get("早餐时听一首喜欢的歌").waitFor();
    await p.getByLabel("大概几点睡着").fill("23:21");await click("昏昏沉沉");await shot("wake");
    const text=await p.locator("body").innerText();assert(!/记不清|做到了|这一步怎么样|继续忙|还没睡/.test(text));
    await click("保存晨起记录");await get("睡眠日历").waitFor();await shot("cal");
    let s=await state(),r=s.calendarDays[0];
    assert.equal(r.date,"2026-12-14");assert.equal(r.screenResult,1);assert(r.actionCompleted&&r.isEarlySleep);assert.equal(r.morningEnergy,"groggy");
    assert.equal(r.bedtime,"23:21");assert(!s.nightPending);
    await click("今晚");await click("事没做完");await click("安排剩下的事");await p.getByLabel("下一步").fill("从第三题接着写");await click("放进明天的待办");
    await get("下一步已经记下了").waitFor();
    await p.evaluate(()=>QuietBack());await p.locator("nav").getByText("待办").click();await get("从第三题接着写").waitFor();await shot("todo");
    await click("导入");await click("添加桌面小部件");assert((await p.evaluate(()=>nativeCalls)).includes("widget"));
    await click("今晚");await p.getByLabel("设置").click();await click("收尾核对");await click("管理使用权限");assert((await p.evaluate(()=>nativeCalls)).includes("usage"));
    for(const [v,i] of [[0,15],[-1,16]]){
      await at(i+"T06:50:10");
      await p.evaluate(([v,i])=>{
        const s=JSON.parse(WananNative.loadState());s.nightPending={monitor:v===0,at:Date.parse("2026-12-"+(i-1)+"T23:05:00+08:00"),target:"23:30",action:"听两首歌"};
        localStorage.setItem("fixture-state",JSON.stringify(s));
      },[v,i]);await p.reload();await p.evaluate(v=>{window.verdict=v;window.granted=v!==-1},v);
      await click("我起床了");await p.getByLabel("大概几点睡着").fill("23:29");await click("一般");await click("保存晨起记录");
      await get("睡眠日历").waitFor();const last=(await state()).calendarDays.at(-1);assert.equal(last.screenResult,v);assert(!last.actionCompleted);
    }
    assert.equal((await state()).quiet.earned,"2026-12-16");await click("今晚");await shot("belly");
    await p.setViewportSize({width:360,height:720});await shot("small");
    await p.getByLabel("切换明暗").click();await shot("dark");
    await at("17T06:50:10");await p.reload();await click("跳过");await click("记昨晚");
    await p.getByLabel("大概几点睡着").fill("00:21");await click("保存晨起记录");await get("睡眠日历").waitFor();
    const afterLate=await state();assert(!afterLate.calendarDays.at(-1).isEarlySleep);
    assert.equal(afterLate.quiet.earned,"2026-12-16");
    await p.evaluate(()=>{const s=JSON.parse(WananNative.loadState());delete s.quiet;
      s.profile.navScheme="sidebar";s.tonightPlan.actionLabel="原计划";s.tonightPlan.actionId="act_custom";
      localStorage.setItem("fixture-state",JSON.stringify(s))});
    await p.reload();await click("放下没做完的事");await click("进入今晚");
    const migrated=await state();assert.equal(migrated.calendarDays.length,4);assert.equal(migrated.ddlItems.length,1);
    assert.equal(migrated.tonightPlan.actionLabel,"原计划");assert.equal(migrated.profile.navScheme,"dots");
    assert.deepEqual(errors,[]);assert.deepEqual(outgoing,[]);
    console.log("PASS onboarding, custom plan, gift, overnight reload, morning, screen verdicts, sleep posture, next-step todo, native bridges, 360/393px");
    }catch(e){console.log(errors,await p.locator("body").innerText());throw e}
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
