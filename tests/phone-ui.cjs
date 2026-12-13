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
    const context=await browser.newContext({viewport:{width:393,height:849},timezoneId:"Asia/Shanghai",userAgent:"Mozilla/5.0 WananXiaojiAndroid/1.7.2-cn"});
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

    await p.goto("https://appassets.androidplatform.net/sleep?client=android-apk");
    await p.getByTestId("sleep-app-shell").waitFor();
    if(await p.getByText("进入今晚",{exact:true}).isVisible().catch(()=>false))await p.getByText("进入今晚",{exact:true}).click();
    else await p.waitForTimeout(5400);
    const state=async()=>p.evaluate(()=>JSON.parse(WananNative.loadState()));
    let first=await state();
    assert.equal(first.profile.isDemoData,false);
    assert.equal(first.calendarDays.length,0);
    const jsonCall=(route,body)=>p.evaluate(async({route,body})=>{
      const response=await fetch("/api/sleep-app/"+route,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body)});
      return response.json();
    },{route,body});
    await p.evaluate(()=>{let v=JSON.parse(WananNative.loadState());v.profile.navScheme="sidebar";localStorage.setItem("fixture-state",JSON.stringify(v));window.WananRecordsChanged()});
    await p.getByTestId('dot-nav-0').waitFor();
    await p.evaluate(()=>{const el=document.querySelector('main');for(const [event,x] of [["touchstart",320],["touchend",18]]){const touch=new Touch({identifier:1,target:el,clientX:x});el.dispatchEvent(new TouchEvent(event,{touches:[touch],changedTouches:[touch],bubbles:true}))}});
    await p.getByTestId("toggle-edit-plan-btn").click();
    await p.getByTestId("own-reason").fill("回宿舍想看视频");
    await p.getByTestId("own-method").fill("洗完澡把手机放在书桌上");
    await p.getByTestId("save-own-plan").click();
    await p.getByTestId("plan-inline-editor").waitFor({state:"hidden",timeout:3000});
    await p.getByTestId("edit-gift").click();
    await p.getByTestId("gift-text").fill("早餐听一首喜欢的歌");
    await p.getByTestId("gift-save").click();
    await p.getByTestId("tonight-capsule-saved").waitFor({timeout:3000});
    assert.equal((await state()).tonightPlan.actionLabel,"洗完澡把手机放在书桌上");
    assert.equal((await state()).tonightCapsule.label,"早餐听一首喜欢的歌");
    await p.waitForTimeout(400);await p.screenshot({path:path.resolve(__dirname,"../../home172.png")});
    let selected=await jsonCall("plan",{mode:"select",reasonId:first.reasonPresets[0].id,actionId:first.reasonPresets[0].actions[0].id});
    assert.equal(selected.ok,true);
    assert.equal((await state()).tonightPlan.actionId,first.reasonPresets[0].actions[0].id);
    await p.evaluate(()=>window.WananRecordsChanged());
    await p.waitForTimeout(100);
    let added=await jsonCall("ddl",{action:"add",title:"物理测试任务",dueAt:new Date(Date.now()+86400000).toISOString(),courseOrGroup:"普通物理"});
    assert.equal(added.ok,true);
    let task=added.state.ddlItems.find(x=>x.title==="物理测试任务");
    const mood=await jsonCall("plan",{mode:"record_morning_feel",energy:"okay"});
    assert.equal(mood.ok,true);assert.ok(Object.values(mood.state.morningFeels).includes("okay"));
    await p.evaluate(id=>{
      const date=new Date(Date.now()+8*3600000).toISOString().slice(0,10);
      window.sampleTip={id,date,slot:"17:15",message:"先做一小段，给晚上留点余地。",scene:"day"};
      window.WananRecordsChanged();
    },task.id);
    const line=p.getByTestId("support-line");
    await line.getByText("物理测试任务",{exact:false}).first().waitFor();
    await p.waitForTimeout(300);await p.screenshot({path:path.resolve(__dirname,'../../wanan-1.7.2-preview.png')});
    await line.getByText("排到今天",{exact:true}).click();
    assert.equal(await line.getByLabel("今天的安排时间").inputValue(),"17:15");
    await line.getByLabel("今天的安排时间").fill("18:25");
    assert.equal((await state()).ddlItems.find(e=>e.id===task.id).scheduledToday,false);
    await p.waitForTimeout(300);await p.screenshot({path:path.resolve(__dirname,'../../preview172.png')});
    await line.getByText("确认时间",{exact:true}).click();
    assert.ok((await state()).ddlItems.find(e=>e.id===task.id).scheduledAt.includes("10:25"));
    assert.equal((await state()).ddlItems.find(e=>e.id===task.id).dueAt,task.dueAt);
    let toggled=await jsonCall("ddl",{action:"toggle",id:task.id});assert.equal(toggled.state.ddlItems.find(x=>x.id===task.id).completed,true);
    let wind=await jsonCall("winddown",{action:"complete"});assert.equal(wind.ok,true);assert.equal(wind.state.tonightPlan.completed,true);
    let settings=await jsonCall("settings",{theme:"night"});assert.equal(settings.state.profile.theme,"night");
    await p.evaluate(()=>window.WananRecordsChanged());
    await p.getByTestId("open-settings-btn").click();
    await p.getByRole("button",{name:"主动建议 · DeepSeek",exact:true}).click();
    await p.getByRole("button",{name:"通知与提醒",exact:true}).click();
    await p.getByRole("button",{name:"添加日程小部件",exact:true}).click();
    await p.getByRole("button",{name:"小米睡眠自动同步",exact:true}).click();
    await p.getByRole("button",{name:"长期健康记录",exact:true}).click();
    assert.equal(await p.getByTestId("choose-nav-sidebar").count(),0);
    await p.getByRole("button",{name:"云端同步与换机",exact:true}).click();
    await p.getByRole("button",{name:"校园连接：早八／考试／预约／学习通",exact:true}).click();
    assert.ok((await p.getByText("晚安小记·国内版 1.7.2-cn",{exact:true}).textContent()).includes("1.7.2"));
    assert.deepEqual(await p.evaluate(()=>nativeCalls.filter(v=>typeof v==="string")),["support","notifications","widget","xiaomi","history","cloud","campus"]);
    await p.getByRole("button",{name:"关闭",exact:true}).click();
    await p.reload();await p.getByTestId("sleep-app-shell").waitFor();
    assert.equal((await state()).profile.theme,"night");
    assert.equal((await state()).ddlItems[0].title,"物理测试任务");
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    const importResult=await jsonCall("ddl/import",{source:"canvas_ics",rawIcsText:"BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nUID:synthetic-canvas\r\nSUMMARY:Canvas 测试事项\r\nDTSTART:20301210T130000Z\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"});
    assert.equal(importResult.ok,true);
    assert.ok(importResult.state.ddlItems.some(v=>v.title==="Canvas 测试事项"));
    const pending=[];
    for(const [title,offset] of [["未来两天未完成",2],["较远未完成",20],["之前未完成",-4],["今天已完成",0]]){
      const response=await jsonCall("ddl",{action:"add",title,dueAt:new Date(Date.now()+offset*86400000+3600000).toISOString()});
      const item=response.state.ddlItems.find(v=>v.title===title);pending.push(item);
      if(title==="今天已完成")await jsonCall("ddl",{action:"toggle",id:item.id});
    }
    await p.evaluate(()=>{window.nativeOpenPage="ddl";window.WananOpenPage();});
    await p.evaluate(()=>window.WananRecordsChanged());
    await p.getByTestId("ddl-page").waitFor();
    for(const item of pending)await p.getByTestId("ddl-row-"+item.id).waitFor();
    const ids=await p.locator('[data-testid^="ddl-row-"]').evaluateAll(nodes=>nodes.map(n=>n.getAttribute("data-testid").replace("ddl-row-","")));
    const unfinished=pending.filter(v=>v.title!=="今天已完成");
    const completed=pending.find(v=>v.title==="今天已完成");
    for(const v of unfinished)assert.ok(ids.indexOf(v.id)<ids.indexOf(completed.id));
    const prior=pending.find(v=>v.title==="之前未完成");
    assert.ok((await p.getByTestId("ddl-row-"+prior.id).locator("xpath=../..").textContent()).includes("之前未完成"));
    assert.ok(!(await p.getByTestId("ddl-row-"+prior.id).textContent()).includes("今天 "));
    const next=pending.find(v=>v.title==="未来两天未完成");
    const button=p.getByTestId("ddl-schedule-"+next.id);
    await button.click();await p.waitForFunction(id=>JSON.parse(WananNative.loadState()).ddlItems.find(v=>v.id===id).scheduledToday,next.id);
    await p.getByTestId("ddl-schedule-"+next.id).click();
    await p.waitForFunction(id=>!JSON.parse(WananNative.loadState()).ddlItems.find(v=>v.id===id).scheduledToday,next.id);
    assert.equal((await state()).ddlItems.find(v=>v.id===next.id).dueAt,next.dueAt);
    await p.getByTestId("quick-add-ddl-input").fill("自选时间事项");
    await p.getByTestId("quick-add-ddl-date").fill("2030-12-10");
    await p.getByTestId("quick-add-ddl-time").fill("18:25");
    await p.getByTestId("add-range").click();
    await p.getByTestId("end-time").fill("20:25");
    await p.getByTestId("quick-add-ddl-submit").click();
    await p.waitForFunction(()=>JSON.parse(WananNative.loadState()).ddlItems.some(v=>v.title==="自选时间事项"));
    assert.equal((await state()).ddlItems.find(v=>v.title==="自选时间事项").dueAt,"2030-12-10T10:25:00.000Z");
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    assert.equal((await state()).ddlItems.find(v=>v.title==="自选时间事项").busyUntil,"2030-12-10T12:25:00.000Z");
    // Only exams, reservations and assignments belong in Todo. Courses are bedtime context.
    await p.evaluate(()=>{
      const raw=WananNative.loadState(),data=JSON.parse(raw),start=new Date(Date.now()+3*3600000).toISOString(),end=new Date(Date.now()+4*3600000).toISOString();
      data.campusTerm={year:2026,semester:"3",confirmed:true};
      data.campusEvents=[
        {id:"fixture-class",title:"合成课表事项",origin:"courses",kind:"class",status:"active",timeConfirmed:true,startsAt:start,endsAt:end,location:"合成教室"},
        {id:"fixture-exam",title:"英汉口译",origin:"exams",kind:"exam",status:"active",timeConfirmed:true,startsAt:"2027-01-13T02:30:00Z",endsAt:"2027-01-13T04:30:00Z",location:"合成考场",reviewSource:"exam-src"},
        {id:"fixture-venue",sourceId:"synthetic-6874",title:"",origin:"venues",kind:"reservation",status:"needs_confirmation",sourceStatus:"1",timeConfirmed:false,reviewSource:"venue-src",date:"2027-01-10"},
        {id:"fixture-gym",title:"学生中心 · 健身房 场地1",origin:"venues",kind:"reservation",status:"needs_confirmation",sourceStatus:"1",timeConfirmed:true,reviewSource:"gym-src",date:"2027-01-10",startsAt:"2027-01-10T13:00:00Z",endsAt:"2027-01-10T14:00:00Z"},
        {id:"fixture-closed",title:"取消的同一时段",origin:"venues",kind:"reservation",status:"cancelled",sourceStatus:"19"},
      ];
      data.ddlItems.push({id:"fixture-est",reviewSource:"est-src",title:"合成倒计时作业",source:"chaoxing",courseOrGroup:"合成课程",completed:false,completedAt:null,scheduledToday:false,dueAt:"",estimatedDueAt:"2027-01-08T02:51:00Z"});
      data.ddlItems.push({id:"fixture-cx",reviewSource:"cx-src",title:"合成学习通作业",source:"chaoxing",courseOrGroup:"合成课程",completed:false,completedAt:null,scheduledToday:false,dueAt:""});
      WananNative.saveState(JSON.stringify(data),raw);WananRecordsChanged();
    });
    const missing=p.getByTestId('incomplete-orders');
    await missing.waitFor();
    const gym=p.getByTestId("ddl-row-fixture-gym");
    assert.match(await gym.textContent(),/学生中心 · 健身房 场地1.*21:00.*22:00/);
    assert.equal(await p.getByTestId("ddl-row-fixture-closed").count(),0);
    await gym.screenshot({path:path.resolve(__dirname,"../../verification172-gym.png")});
    assert.equal(await p.getByTestId('ddl-row-fixture-venue').count(),0);
    await missing.getByText('重新读取预约').click();
    assert.ok(await p.evaluate(()=>nativeCalls.some(c=>c.source==='venues')));
    await missing.getByText('展开核对').click();
    for(const id of ["fixture-exam","fixture-venue","fixture-cx"])await p.getByTestId("ddl-row-"+id).waitFor();
    assert.equal(await p.locator('[data-testid="campus-page"]').count(),0);
    await p.getByTestId("todo-campus-connect").click();
    await p.getByTestId("todo-sources").click();
    assert.ok(await p.evaluate(()=>nativeCalls.includes('todo-sources')));
    assert.equal(await p.getByTestId('ddl-row-fixture-closed').count(),0);
    assert.equal(await p.getByTestId('ddl-row-fixture-class').count(),0);
    assert.equal(await p.getByTestId('kind-fixture-exam').textContent(),'【考试】英汉口译');
    assert.ok((await p.getByTestId('ddl-row-fixture-exam').textContent()).includes('2027-01-13 10:30'));
    assert.equal(await p.getByTestId('ddl-schedule-fixture-exam').count(),0);
    assert.equal(await p.getByTestId('ddl-toggle-fixture-exam').isDisabled(),true);
    assert.equal(await p.getByRole('button',{name:/这次不提醒|恢复提醒/}).count(),0);
    const exam=p.getByTestId('ddl-row-fixture-exam');
    await exam.getByTestId('review-fixture-exam').click();
    assert.ok((await exam.getByTestId('review-editor-fixture-exam').textContent()).includes('提前一周提醒'));
    assert.equal(await exam.getByLabel('开始时间',{exact:true}).inputValue(),'2027-01-13T10:30');
    assert.equal(await exam.getByLabel('结束时间',{exact:true}).inputValue(),'2027-01-13T12:30');
    await exam.getByLabel('结束时间',{exact:true}).fill('2027-01-13T09:00');
    await exam.getByRole('button',{name:'已核对，保存',exact:true}).click();
    await exam.getByRole('alert').waitFor();
    await exam.getByLabel('结束时间',{exact:true}).fill('2027-01-13T12:30');
    await exam.getByRole('button',{name:'已核对，保存',exact:true}).click();
    await exam.getByRole('button',{name:'修改内容与时间',exact:true}).waitFor();
    assert.ok((await exam.textContent()).includes('考试提前一周提醒'));
    await p.evaluate(()=>{WananNative.examWeekReminderEnabled=()=>false;WananRecordsChanged();});
    await exam.getByText('考试一周提醒已关闭',{exact:true}).waitFor();
    await p.evaluate(()=>{WananNative.examWeekReminderEnabled=()=>true;WananRecordsChanged();});
    await exam.getByText('考试提前一周提醒',{exact:true}).waitFor();
    await p.getByTestId('ddl-schedule-fixture-exam').click();
    await p.waitForFunction(()=>JSON.parse(WananNative.loadState()).campusEvents.find(v=>v.id==='fixture-exam').scheduledToday);
    await p.getByTestId('ddl-schedule-fixture-exam').click();
    await p.waitForFunction(()=>!JSON.parse(WananNative.loadState()).campusEvents.find(v=>v.id==='fixture-exam').scheduledToday);
    const venue=p.getByTestId('ddl-row-fixture-venue');
    assert.ok((await venue.textContent()).includes('场馆订单 · 尾号 6874'));
    assert.ok((await venue.textContent()).includes('2027-01-10 · 时段待补全'));
    assert.ok(!(await venue.textContent()).includes('平台状态'));
    await venue.getByTestId('review-fixture-venue').click();
    assert.ok(!(await venue.getByTestId('review-editor-fixture-venue').textContent()).includes('一周'));
    assert.equal(await venue.getByLabel('开始时间',{exact:true}).inputValue(),'');
    assert.equal(await venue.getByLabel('结束时间',{exact:true}).inputValue(),'');
    await venue.getByLabel('事项名称',{exact:true}).fill('合成学生中心健身房');
    await venue.getByLabel('开始时间',{exact:true}).fill('2027-01-10T18:00');
    await venue.getByLabel('结束时间',{exact:true}).fill('2027-01-10T19:00');
    await venue.getByRole('button',{name:'已核对，保存',exact:true}).click();
    await venue.getByRole('button',{name:'修改内容与时间',exact:true}).waitFor();
    await missing.waitFor({state:'detached'});
    assert.equal(await p.getByTestId('kind-fixture-exam').textContent(),'【考试】英汉口译');
    const est=p.getByTestId('ddl-row-fixture-est');
    assert.ok((await est.textContent()).includes('预计截止 2027-01-08 10:51'));
    await est.getByTestId('review-fixture-est').click();
    assert.equal(await est.getByLabel('截止时间',{exact:true}).inputValue(),'2027-01-08T10:51');
    await est.getByRole('button',{name:'取消',exact:true}).click();
    assert.equal((await state()).ddlItems.find(v=>v.id==='fixture-est').dueAt,'');
    const cx=p.getByTestId('ddl-row-fixture-cx');
    await cx.getByTestId('review-fixture-cx').click();
    assert.ok(!(await cx.getByTestId('review-editor-fixture-cx').textContent()).includes('一周'));
    assert.equal(await cx.getByLabel('截止时间',{exact:true}).inputValue(),'');
    for(const width of [393,360]){await p.setViewportSize({width,height:849});assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);}
    await p.waitForTimeout(400);
    await p.evaluate(()=>window.scrollTo(0,0));
    await p.screenshot({path:path.resolve(__dirname,'../../verification172-review-editor.png'),fullPage:true});
    await cx.getByText('按剩余时间换算',{exact:true}).click();
    await cx.getByLabel('剩余小时').fill('344');await cx.getByLabel('剩余分钟').fill('60');
    await cx.getByText('换算并填入').click();await cx.getByRole('alert').waitFor();
    await cx.getByLabel('剩余分钟').fill('25');await cx.getByText('换算并填入').click();
    const shown=await cx.getByLabel('截止时间',{exact:true}).inputValue();
    assert.ok(Math.abs(Date.parse(shown+':00+08:00')-await p.evaluate(()=>Date.now())-(344*60+25)*60000)<61000);
    assert.equal((await state()).ddlItems.find(v=>v.id==='fixture-cx').dueAt,'');
    await cx.getByLabel('事项名称',{exact:true}).fill('核对后的合成学习通作业');
    await cx.getByLabel('截止时间',{exact:true}).fill('2030-12-12T23:30');
    await cx.getByRole('button',{name:'已核对，保存',exact:true}).click();
    await p.waitForFunction(()=>JSON.parse(WananNative.loadState()).ddlItems.find(v=>v.id==='fixture-cx').dueAt==='2030-12-12T15:30:00.000Z');
    await cx.getByRole('button',{name:'修改内容与时间',exact:true}).waitFor();
    assert.ok((await cx.textContent()).includes('2030-12-12 23:30'));
    await p.getByTestId("ddl-toggle-fixture-exam").click();
    await p.waitForFunction(()=>JSON.parse(WananNative.loadState()).campusEvents.find(v=>v.id==="fixture-exam").completed);
    await p.waitForFunction(()=>{const ids=Array.from(document.querySelectorAll('[data-testid^="ddl-row-"]')).map(n=>n.getAttribute('data-testid'));return ids.indexOf('ddl-row-fixture-venue')>=0&&ids.indexOf('ddl-row-fixture-exam')>ids.indexOf('ddl-row-fixture-venue');});
    const rows=await p.locator('[data-testid^="ddl-row-"]').evaluateAll(nodes=>nodes.map(n=>n.getAttribute("data-testid")));
    assert.ok(rows.indexOf("ddl-row-fixture-venue")<rows.indexOf("ddl-row-fixture-exam"));
    assert.equal(await p.getByTestId("ddl-row-fixture-class").count(),0);
    await p.evaluate(()=>{
      const raw=WananNative.loadState(),data=JSON.parse(raw);data.campusTerm.confirmed=false;
      data.campusCoursePatterns=[{id:"fixture-pattern",title:"待确认教学周课程",termKey:"2026-3",weekday:1,weeks:"1-16周",periods:"1-2",location:"合成教室"}];
      WananNative.saveState(JSON.stringify(data),raw);WananRecordsChanged();
    });
    assert.equal(await p.getByTestId("ddl-row-fixture-pattern").count(),0);
    await p.evaluate(()=>{
      const raw=WananNative.loadState(),data=JSON.parse(raw);
      const tomorrow=new Date(Date.now()+86400000);
      const day=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai'}).format(tomorrow);
      data.campusEvents.push({id:'early8',title:'合成早八',kind:'class',origin:'courses',status:'active',startsAt:day+'T08:00:00+08:00',location:'合成教室'});
      WananNative.saveState(JSON.stringify(data),raw);window.nativeOpenPage='tonight';WananOpenPage();WananRecordsChanged();
    });
    await p.getByTestId('tomorrow-early-class').waitFor();
    await p.evaluate(()=>window.scrollTo(0,0));
    await p.screenshot({path:path.resolve(__dirname,'../../verification172-tonight-early8.png'),fullPage:true});
    assert.ok((await p.getByTestId('tomorrow-early-class').textContent()).includes('明早8:00有课'));
    assert.ok((await p.getByTestId('tomorrow-early-class').textContent()).includes('合成早八'));
    await p.evaluate(()=>{window.nativeOpenPage='ddl';WananOpenPage();});
    await p.getByTestId('ddl-page').waitFor();
    assert.equal(await p.getByTestId('ddl-row-early8').count(),0);
    for(const width of [393,360]){
      await p.setViewportSize({width,height:849});
      assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    }
    await p.setViewportSize({width:393,height:849});
    await p.evaluate(()=>window.scrollTo(0,0));
    await p.screenshot({path:path.resolve(__dirname,"../../verification172-todos-night.png"),fullPage:true});
    const warm=await jsonCall("settings",{theme:"warm"});assert.equal(warm.ok,true);assert.equal(warm.state.profile.theme,"warm");await p.evaluate(()=>window.WananRecordsChanged());
    await p.waitForTimeout(400);
    await p.screenshot({path:path.resolve(__dirname,"../../verification172-todos-day.png"),fullPage:true});
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    // A completed imported task can be hidden locally and stays out of the displayed list.
    await p.getByTestId("ddl-delete-fixture-cx").click();
    await p.getByTestId("ddl-row-fixture-cx").waitFor({state:"detached"});
    assert.equal((await state()).ddlItems.find(i=>i.id==="fixture-cx").hidden,true);
    assert.ok((await p.evaluate(()=>nativeCalls)).some(v=>v.campusId==="fixture-exam"&&v.action==="toggle"));
    // The redesigned calendar must still show the user's action and result in each recorded cell.
    const dates=await p.evaluate(()=>{
      const raw=WananNative.loadState(),data=JSON.parse(raw),ym=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai'}).format(new Date()).slice(0,7);
      const dates=['01','02','03'].map(day=>ym+'-'+day);
      data.calendarDays=dates.map((date,i)=>({date,bedtime:'23:20',wakeTime:'07:00',isEarlySleep:i===0,sleepQuality:'good',wearableSource:'xiaomi',reasonId:data.reasonPresets[0].id,actionId:'fixture-action',actionLabel:i===2?'把手机收起来，给明天留一点精神':'收好手机',actionShortTag:'收好手机',actionCompleted:i<2,morningEnergy:'okay',statusNote:'合成记录'}));
      WananNative.saveState(JSON.stringify(data),raw);WananRecordsChanged();return dates;
    });
    await p.getByTestId('dot-nav-1').click();
    await p.getByTestId('calendar-page').waitFor();
    for(const date of dates)await p.getByTestId('calendar-action-'+date).waitFor();
    assert.equal(await p.getByTestId('calendar-result-'+dates[0]).textContent(),'完成');
    assert.equal(await p.getByTestId('calendar-result-'+dates[2]).textContent(),'经验');
    await p.getByTestId('calendar-cell-'+dates[2]).click();
    assert.ok((await p.getByTestId('calendar-day-detail').textContent()).includes('把手机收起来，给明天留一点精神'));
    for(const width of [360,393]){
      await p.setViewportSize({width,height:849});
      assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    }
    await p.waitForTimeout(400);
    await p.evaluate(()=>window.scrollTo(0,0));
    await p.screenshot({path:path.resolve(__dirname,'../../verification172-calendar-day.png'),fullPage:true});
    await p.getByTestId('open-settings-btn').click();
    await p.getByTestId('replay-splash-btn').click();
    await p.getByTestId('splash-calendar').waitFor();
    assert.ok((await p.getByTestId('calendar-action-'+dates[2]).textContent()).includes('把手机收起来'));
    await p.getByTestId('skip-splash-btn').click();
    await p.getByTestId('open-settings-btn').click();
    await p.getByRole('button',{name:'关闭',exact:true}).click();
    await p.getByTestId('settings-sheet').waitFor({state:'detached'});
    await p.emulateMedia({reducedMotion:'reduce'});
    await p.getByTestId('dot-nav-2').click();
    await p.getByTestId('ddl-page').waitFor();
    assert.equal(await p.getByTestId('settings-sheet').count(),0);
    // No request for the page, assets or daily actions went to a hosted service.
    assert.deepEqual(outgoing,[]);
    assert.deepEqual(errors,[]);
    console.log("PASS phone UI: native settings entries, version, persistence, future-only groups, all unfinished before completed, same-button undo, unchanged deadline, date/time input and notification/widget deep link; exams/venues/assignments in Todo, courses excluded, tomorrow early8 on Tonight, content/time review, full exam ranges, week reminder labels, no invented homework time, no mute buttons and native review persistence at 393/360px");
  }finally{await browser.close();}
})().catch(error=>{console.error(error);process.exitCode=1;});
