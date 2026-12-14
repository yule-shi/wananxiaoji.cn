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

    p.setDefaultTimeout(3800);
    const get=t=>p.getByText(t,{exact:t!=="给自己留点时间"}).first(), click=t=>get(t).click();
    const state=()=>p.evaluate(()=>JSON.parse(WananNative.loadState()));
    const at=async t=>p.clock.setFixedTime(new Date("2026-12-"+t+"+08:00"));
    const shot=async tag=>{
      await p.waitForTimeout(130);
      await p.screenshot({path:"../"+tag+"180.png",fullPage:true});
      assert.equal(await p.evaluate(()=>document.body.scrollWidth<=window.innerWidth),true,tag);
    };
    await at("16T13:15:00");
    await p.goto("https://appassets.androidplatform.net/sleep?client=android-apk");
    await click("给自己留点时间");await click("显示交大校园入口");await click("进入今晚");
    await p.getByLabel("设置").click();
    for(const n of ["通知与提醒","日程小部件","云端同步与换机","主动建议","数据来源","小米运动健康","长期健康记录","交大校园与学习通"])await click(n);
    assert.deepEqual(await p.evaluate(()=>nativeCalls),["notifications","widget","cloud","support","xiaomi","history","campus"]);
    await p.evaluate(()=>{let v=JSON.parse(WananNative.loadState());v.profile.navScheme="sidebar";localStorage.setItem("fixture-state",JSON.stringify(v));window.WananRecordsChanged()});
    await p.reload();await p.getByTestId("nav-scheme-dots").waitFor();
    const jsonCall=(route,body)=>p.evaluate(async({route,body})=>{
      const response=await fetch("/api/sleep-app/"+route,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body)});
      return response.json();
    },{route,body});
    const importResult=await jsonCall("ddl/import",{source:"canvas_ics",rawIcsText:"BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nUID:synthetic-canvas\r\nSUMMARY:Canvas 测试事项\r\nDTSTART:20301210T130000Z\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"});
    assert.equal(importResult.ok,true);
    assert.ok(importResult.state.ddlItems.some(v=>v.title==="Canvas 测试事项"));
    const pending=[];
    for(const [title,offset] of [["未来两天未完成",2],["较远未完成",20],["之前未完成",-4],["今天已完成",0]]){
      const response=await jsonCall("ddl",{action:"add",title,dueAt:new Date(Date.parse("2026-12-16T13:15:00+08:00")+offset*86400000+3600000).toISOString()});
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
    await p.locator("summary").first().click();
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
    await gym.screenshot({path:path.resolve(__dirname,"../../verification180-gym.png")});
    assert.equal(await p.getByTestId('ddl-row-fixture-venue').count(),0);
    await missing.getByText('重新读取预约').click();
    assert.ok(await p.evaluate(()=>nativeCalls.some(c=>c.source==='venues')));
    await missing.getByText('展开核对').click();
    for(const id of ["fixture-exam","fixture-venue","fixture-cx"])await p.getByTestId("ddl-row-"+id).waitFor();
    assert.equal(await p.locator('[data-testid="campus-page"]').count(),0);
    await click("导入");await click("Canvas、日历与笔记");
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
    await p.screenshot({path:path.resolve(__dirname,'../../verification180-review-editor.png'),fullPage:true});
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
    await p.getByText("明早 8:00 有课 · 合成早八").waitFor();
    assert.deepEqual(errors,[]);assert.deepEqual(outgoing,[]);
    console.log("PASS settings, Canvas, time ranges, priority, past unfinished, schedule/undo, SJTU exam, gym, homework, review, early class");
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
