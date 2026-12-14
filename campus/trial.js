
'use strict';
const root=document.getElementById('app'),pet=document.getElementById('pet').innerHTML;
const types=['待判断','作业','考试','预约','课程'], origins=['示例','日历文件','手动核对'], reasons=['还想玩会儿','事情没做完','脑子停不下来'];
const actions=[['听两首歌，再去洗漱','把手机放到够不着的地方'],['写下明天接着做的第一步','只收好现在打开的资料'],['把惦记的事写在纸上','关掉大灯，坐一会儿']];
const questions=[
 ['和原页面对照，结果怎么样？',['一致','漏了','时间错了','类型错了','多出了','没核对']],
 ['哪一步最费劲？',['找日历文件','选文件','核对时间','安排今晚','没卡住']],
 ['看完建议，你会怎么做？',['早点停下','照原计划','继续赶事','说不准']],
 ['这段话听起来怎么样？',['松了口气','没什么感觉','有点被催']],
 ['你愿意用哪种方式？',['手动选时间','自己选文件','学校只读授权','都不用']]
];
let s,page,err,round=0,busy=false,hiddenAt=0;
const now=()=>Date.now(),today=()=>day(now());
function reset(){
  round++;busy=false;hiddenAt=0;
  s={source:0,items:[],stats:null,answer:[],why:0,act:0,at:"23:00",manualFrom:"home"};
  show('home')
}
function btn(title,id,c=''){return `<button class="${c}" data-do="${id}">${title}</button>`}
function row(a,b,id,label='选择'){return `<button class="row" data-do="${id}"><span>${a}<small>${b}</small></span><i>${label}</i></button>`}
function choices(list,k,index){return `<div class="choices">${list.map((a,i)=>`<button data-do="${k}:${i}" aria-pressed="${index===i}">${a}</button>`).join('')}</div>`}
function startLink(url,label){return `<a class="link" target="${nativeApp?'_self':'_blank'}" rel="noopener noreferrer" referrerpolicy="no-referrer" href="${url}">${label}</a>`}
function label(t){let n=(day(t)-today())/DAY;return (['今天','明天','后天'][n]||date(t).slice(5).replace('-','/'))+' '+clock(t)}
function show(k,stay=false,msg=''){
  page=k;err=msg;let top=window.scrollY;
  let back=k==='home'?'<b>晚安小记 <small>校园体验</small></b>':btn('返回','back','flat');
  let title=k==='home'?btn('隐私说明','info','flat'):btn('清空退出','exit','flat');
  root.innerHTML=`<header>${back}${title}</header>`+pages[k]();
  window.scrollTo(0,stay?top:0)
}
function confirmed(){return s.items.filter(v=>v.ok&&v.kind&&v.time>=now()).sort((a,b)=>a.time-b.time)}
function summary(){
  let small=confirmed(),early=small.some(i=>i.kind===4&&day(i.time)===today()+DAY&&clock(i.time).startsWith('08:'));
  let list=small.filter(i=>i.kind!==4),first=list[0];
  let text=early?'明早有八点的课':'';
  if(first)text+=(text?' · ':'')+label(first.time)+' '+types[first.kind]+(first.kind===1?'截止':'开始');
  if(!text)text='已选的课程里，没有明天的早八';
  return {text,early,list}
}
const pages={
 home(){return `<div class="intro center">${pet}<h1>今晚，几点能收工？</h1><p>看看明天的安排，再决定今晚怎么过</p></div>
 ${row('拿一份样例试试','明早有课，还有份作业没交','demo','直接试')}
 ${row('从交大 Canvas 导入','自己选日历文件，不交出账号','import','去导入')}
 ${row('对照交我办或学习通','只选事项和时间，不用填课程名','manual','手动选')}
 <div class="pad hint center">学生项目 · 无需登录 · 本轮记录不保存</div>`},
 info(){return `<h1>这次体验会留下什么？</h1>
 <h2>你手里的文件</h2><p>自愿选取自己的日历后，本机临时读取文件，判断事项类型与开始时间。原文件可能含私人信息，请勿转发。清空不会删除你下载的文件。</p>
 <h2>本轮记录</h2><p>只在当前页面内存中使用。清空、刷新或关闭即结束，切到后台约五分钟后返回也会重置。${nativeApp?'安装包未申请联网权限。':'网页托管方可能处理访问日志。打开学校页面后，由学校提供服务。'}</p>
 <h2>反馈由你决定</h2><p>不会自动发送。只需告诉邀请你的同学哪里不好用，随时可以退出或联系邀请人删除已发的反馈。请勿提供原文件、截图或账号信息。</p>
 ${btn('知道了','home','main')}`},
 import(){return `<h1>从 Canvas 带回作业</h1><p>只在学校页面登录。已有文件可直接选。</p>
 <div class="steps"><h2>先下载日历</h2><p class="hint">请核对学校域名 oc.sjtu.edu.cn</p>
 ${`<div class="line">${startLink('https://oc.sjtu.edu.cn/calendar','打开交大 Canvas 日历')}${startLink('https://oc.sjtu.edu.cn/','学校入口')}</div>`}
 <p>在浏览器的「日历」侧栏点 <b>日历源</b>（Calendar Feed），再点「点击查看日历源」下载 .ics。不要复制或发送订阅链接。</p></div>
 <details><summary>手机上找不到日历源？</summary><p>用系统浏览器打开学校网站，菜单中切换「桌面版网站」或「请求桌面网站」。下载后回到这里，在「文件」的「下载」里选取。若弹出订阅窗口，先取消，改用手动选择。</p></details>
 <h2>再选自己的文件</h2><p class="hint">仅本机临时读取类型和时间，最多 1 MB。日历不含 Canvas 的个人 To Do。只导入一次，不会自动更新。</p>
 ${err?`<div role="alert" class="error">${err}</div>`:''}
 <label class="pick main">${busy?'读取中…':'选择已下载的日历'}<input aria-label="选择日历文件" type="file" accept=".ics,text/calendar" ${busy?'disabled':''}></label>
 <div class="pair">${btn('只填一条时间','manual','alt')}${btn('遇到问题，去反馈','fail','alt')}</div>`},
 manual(){
  return `<h1>选一条最近的安排</h1><p>对照学校的记录，只填类型和时间。</p>
  ${nativeApp?'':`<div class="line">${startLink('https://j.sjtu.edu.cn/app/ui/timetable','我的课表')}${startLink('https://j.sjtu.edu.cn/app/ui/exam','我的考试')}${startLink('https://j.sjtu.edu.cn/app/ui/index','学在交大')}</div>`}
  <h2>是什么事？</h2>${choices(types.slice(1),'kind',s.temp.kind-1)}
  <h2>${s.temp.kind===1?'作业截止':'开始'}时间</h2>
  <div class="pair"><input aria-label="日期" type="date" id="date" min="${date(today())}" max="${date(today()+13*DAY)}" value="${s.temp.date}"><input aria-label="时间" type="time" id="time" value="${s.temp.time}"></div>
  <p class="hint space">北京时间 · 含今天共 14 天。课程只看明早八点，预约请确认仍有效。</p>
  <div id="problem" role="alert" class="error"></div>${btn('加入核对清单','add','main')}`
 },
 review(){
   const n=confirmed().length,r=s.stats;
   return `<span class="tag">${origins[s.source]} · 北京时间</span><h1>时间对得上吗？</h1>
   <p>逐条选类型，核对后点「确认」。作业看截止时间，其他看开始时间。</p>
   ${r?`<details><summary>日历读到 ${r.items.length} 条候选 · 查看范围</summary><p class="hint">仅取今天起 14 天内还没发生的前 40 条。范围外 ${r.expired} 条，跳过 ${r.skip} 条取消、重复规则或时间不明确的记录，重复标识 ${r.repeat} 次，超出上限 ${r.more} 条。按日历开始时刻显示，和作业截止时间可能不同。异常请手动补一条。</p></details>`:''}
   ${s.items.length?'':'<div class="tip">没找到可核对的记录。可以手动加一条，也可以直接反馈。</div>'}
   ${s.items.map((v,i)=>`<div class="item"><div class="line"><strong>${label(v.time)}</strong><span class="muted">${v.manual?'手动':s.source===0?'示例':'日历'} ${i+1}</span></div><div class="line"><div class="sel"><select aria-label="第${i+1}条类型" data-idx="${i}">${types.map((k,j)=>`<option value="${j}" ${v.kind===j?'selected':''}>${k}</option>`).join('')}</select></div>
   ${btn('改时间','edit:'+i,'flat')}<button data-do="ok:${i}" aria-pressed="${v.ok}" ${v.kind?'':'disabled'}>${v.ok?'已确认':'确认'}</button></div></div>`).join('')}
   ${btn('补一条安排','manual','alt')}<p class="hint center">只用确认过的记录。课程不会进入待办。</p>
   <div class="foot">${n?btn('看看今晚怎么安排 · '+n,'plan','main'):btn('反馈导入问题','feedback','main')}</div>`
 },
 plan(){
   let {text,early,list}=summary(),urgent=list.find(x=>x.kind===1&&x.time<today()+DAY);
   let l=urgent?'先核对今天到期的作业。还有时间的话，给自己留几分钟歇一歇。':early?'明早要出门，今晚少留一件事给睡前。':list.some(x=>x.kind===2&&x.time<today()+7*DAY)?'考试在这几天，先定好今天复习到哪儿。':'今晚做到哪儿，可以由你来定。';
   return `<div class="center">${pet.replace('<svg ','<svg class="mini" ')}<h1>给今晚留点空</h1></div>
   <div class="tip"><b>${text}</b><p>${l}</p>${list.length>1?`<details><summary>其余 ${list.length-1} 条安排</summary>${list.slice(1).map(x=>`<p>${label(x.time)}　${types[x.kind]}</p>`).join('')}</details>`:''}</div>
   <h2>今晚最容易卡在哪儿？</h2>${choices(reasons,'why',s.why)}
   <h2>试试哪一步？</h2>${choices(actions[s.why],'act',s.act)}
   <div class="line pad"><label for="at">想几点收尾</label><input id="at" type="time" value="${s.at}"></div>
   ${btn('预览睡前这句话','night','main')}<p class="hint center space">只预览，不设置闹钟或通知</p>`
 },
 night(){return `<div class="center intro">${pet}<p class="tag">${s.at} · 睡前预览</p><h1 class="space">${['这会儿，留给自己','今天先停在这里','还有些事放不下？'][s.why]}</h1>
 <div class="box"><strong>${actions[s.why][s.act]}</strong></div><p>${['今天也给自己留了点时间。','记好下一步，明天就知道从哪儿接着做了。','先让脑袋歇一会儿。'][s.why]}</p></div>
 ${btn('说说用起来怎么样','feedback','main')}${btn('换个办法','plan','alt')}`},
 feedback(){return `<h1>只聊使用感受</h1><p>都可以跳过。选完先看一眼，是否分享由你决定。</p>
 ${questions.map(([q,o],i)=>i===0&&s.source!==1?'':`<h2>${q}</h2>${choices(o,'q'+i,s.answer[i])}`).join('')}
 ${btn('预览反馈','report','main')}`},
 report(){
   let lines=['校园体验 0.1 · '+origins[s.source]];
   s.answer.forEach((a,i)=>{if(a>=0)lines.push(['核对','卡点','打算','感受','偏好'][i]+'　'+questions[i][1][a])});
   return `<h1>这些话，可以带走</h1><p>不会自动提交。可以念给邀请人听，或长按选中下面的文字私发。</p>
   <div class="box report">${lines.join('\n')}</div>
   <p class="hint">请勿附上截图、文件或订阅链接。私信会显示你的社交账号。</p>${btn('清空本轮记录','home','main')}${btn('返回修改','feedback','alt')}`},
 exit(){return `<h1>结束这次体验？</h1><p>清空本轮选择和日程。下载目录里的原文件需自行删除。</p>${btn('清空并回到首页','home','main')}${btn('继续体验','back','alt')}`}
};
function manual(i=-1){
 s.manualFrom=page;s.edit=i;
 let x=s.items[i]||{kind:1,time:today()+DAY+20*3600000};
 s.temp={kind:x.kind||1,date:date(x.time),time:clock(x.time)};
 show('manual')
}
function back(){
 let to={home:'',import:'home',info:'home',manual:s.manualFrom,review:s.originPage,plan:'review',night:'plan',feedback:s.last,report:'feedback',exit:s.exitFrom}[page];
 if(!to)return false;
 if(to==='home'||to==='import'){if(to==='home')reset();else{reset();show('import')}}else show(to);
 return true
}
window.goBack=back;
root.addEventListener('click',e=>{
 let node=e.target.closest('[data-do]');if(!node)return;
 let [a,v]=node.dataset.do.split(':'),i=Number(v);
 if(a==='home')return reset();
 if(a==='exit'){if(busy){busy=false;round++}if(page==='exit')return back();s.exitFrom=page;return show(a)}
 if(a==='back')return back();
 if(busy)return;
 if(a==='fail'){s.source=1;s.last='import';return show('feedback')}
 if(a==='demo'){
   s.originPage='home';
   const d=date(today()+DAY).replace(/-/g,'');
   s.items=readICS(`BEGIN:VCALENDAR
BEGIN:VEVENT
SUMMARY:上课
DTSTART;TZID=Asia/Shanghai:${d}T080000
END:VEVENT
BEGIN:VEVENT
SUMMARY:演示作业
DTSTART:${d}T090000Z
END:VEVENT
END:VCALENDAR`,now()).items;
   s.source=0;return show('review')
 }
 if(a==='edit'||a==='manual')return manual(a==='edit'?i:-1);
 if(a==='add'){
   let t=Date.parse(s.temp.date+'T'+s.temp.time+':00+08:00');
   if(!(t>now()&&t<today()+14*DAY))return document.getElementById('problem').textContent='请选从现在起、含今天 14 天内的时间';
   let x={kind:s.temp.kind,time:t,ok:true,manual:true};
   if(s.edit>=0)s.items[s.edit]=x;else s.items.push(x);
   if(s.manualFrom!=='review'){s.source=2;s.originPage='home';s.answer=[]}
   return show('review')
 }
 if(a==='ok'){s.items[i].ok=!s.items[i].ok;return show(page,true)}
 if(a==='kind'){s.temp.kind=i+1;return show(page,true)}
 if(a==='why'){s.why=i;s.act=0;return show(page,true)}
 if(a==='act'){s.act=i;return show(page,true)}
 if(a==='feedback')s.last=page;
 if(a[0]==='q'){let j=+a.slice(1);s.answer[j]=s.answer[j]===i?-1:i;return show(page,true)}
 if(a==='night'&&!s.at)return document.getElementById('at').focus();
 if(a==='plan'&&!confirmed().length)return show('review');
 show(a)
});
root.addEventListener('input',e=>{
 let t=e.target;if(t.id==='at')s.at=t.value;
 if(t.id==='date'||t.id==='time')s.temp[t.id]=t.value
});
root.addEventListener('change',async e=>{
 const t=e.target;
 if(t.tagName==='SELECT'){let item=s.items[+t.dataset.idx];item.kind=+t.value;item.ok=false;return show(page,true)}
 if(t.type!=='file'||nativeApp)return;
 const f=t.files[0];t.value='';if(!f)return;
 if(f.size>1048576||!f.name.toLowerCase().endsWith('.ics'))return invalid();
 const current=round;window.busyFile();
 try{const bytes=await f.arrayBuffer();if(current===round)receive(new Uint8Array(bytes))}
 catch{if(current===round)invalid()}
});
function invalid(){busy=false;if(page==='import')show(page,true,'没读到日历。请选 1 MB 内的 .ics 文件，也可以手动填写。')}
window.busyFile=()=>{if(page==='import'){busy=true;show('import',true)}};
window.fromPhone=b=>{if(nativeApp&&busy)receive(Uint8Array.from(atob(b),c=>c.charCodeAt(0)))};
function receive(bytes){
 busy=false;if(page!=='import')return;
 try{let res=readICS(new TextDecoder('utf-8',{fatal:true}).decode(bytes),now());
 s.stats=res;s.items=res.items.map(v=>({...v}));s.source=1;s.originPage='import';show('review')}
 catch{invalid()}
}
document.addEventListener('visibilitychange',()=>{if(document.hidden)hiddenAt=now();else if(hiddenAt&&now()-hiddenAt>=300000)reset()});
window.addEventListener('pagehide',reset);
reset();

