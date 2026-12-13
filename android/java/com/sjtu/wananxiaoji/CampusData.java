package com.sjtu.wananxiaoji;

import org.json.*;
import java.time.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Parsing and reconciliation only. No credentials, Android APIs or network. */
final class CampusData {
    static final ZoneId CN=ZoneId.of("Asia/Shanghai");
    static final class Batch {
        final String source;
        final JSONArray events=new JSONArray(),patterns=new JSONArray(),ddls=new JSONArray();
        final Set<String> successfulCourses=new HashSet<>();
        final ArrayList<String> warnings=new ArrayList<>();
        int courseRows;
        String courseSummary(){
            return "读取成功，本学期返回 "+courseRows+" 条课表记录，整学期课时用于安排建议。其中 "+patterns.length()+" 条早八安排，已匹配 "+events.length()+" 次具体日期。所有课程都不进待办。";
        }
        String termKey="";
        boolean partial;
        JSONObject term;
        Batch(String source){this.source=source;}
        int count(){return events.length()+patterns.length()+ddls.length();}
    }
    static String clean(String s){return s==null?"":s.replaceAll("(?is)<script\\b.*?</script>|<style\\b.*?</style>"," ").replaceAll("<[^>]+>"," ")
            .replace("&nbsp;"," ").replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").replaceAll("\\s+"," ").trim();}
    static String text(JSONObject o,String... keys){if(o==null)return "";for(String k:keys){String s=o.optString(k,"");if(!s.isEmpty()&&!s.equals("null"))return clean(s);}return "";}
    static String id(String s){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(int i=0;i<12;i++)out.append(String.format(Locale.ROOT,"%02x",b[i]&255));return out.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    static JSONObject object(String raw)throws Exception{
        if(raw==null||!raw.trim().startsWith("{"))throw new IllegalStateException("来源未返回有效数据，请在官方页面完成登录后重试。");
        JSONObject o=new JSONObject(raw);
        if(o.has("success")&&!o.optBoolean("success")||o.has("errno")&&o.optInt("errno")!=0||o.has("code")&&Arrays.asList(401,403,500).contains(o.optInt("code")))throw new IllegalStateException("来源拒绝读取，请重新登录。");
        return o;
    }
    static JSONObject defaultTerm(long now) throws Exception {
        LocalDate day=Instant.ofEpochMilli(now).atZone(CN).toLocalDate();int year=day.getMonthValue()>=9?day.getYear():day.getYear()-1;
        String semester=day.getMonthValue()>=9||day.getMonthValue()<=2?"3":day.getMonthValue()<=7?"12":"16";
        return new JSONObject().put("year",year).put("semester",semester).put("weekOneMonday","").put("confirmed",false);
    }
    static String termKey(JSONObject term){return term.optInt("year")+"-"+term.optString("semester");}
    static Batch courses(JSONObject payload,JSONObject term) throws Exception {
        JSONArray list=payload.optJSONArray("kbList");if(list==null)throw new IllegalStateException("课表结构有变化，原有记录已保留。");
        Batch b=new Batch("courses");b.courseRows=list.length();b.termKey=termKey(term);
        for(int i=0;i<list.length();i++){
            JSONObject row=list.optJSONObject(i);if(row==null)continue;
            String title=text(row,"kcmc","courseName"),weeks=text(row,"zcd"),periods=text(row,"jcs","jc");
            int weekday=row.optInt("xqj",0);if(weekday==0){String d=text(row,"xqjmc");String[] ds={"一","二","三","四","五","六","日"};for(int x=0;x<7;x++)if(d.contains(ds[x]))weekday=x+1;}
            if(title.isEmpty()||weekday<1||weekday>7){b.partial=true;b.warnings.add("有课表行缺少课程或星期信息");continue;}
            String sourceId=text(row,"jxb_id","jxbmc","kch_id","kch");
            JSONObject pattern=new JSONObject().put("id","course-pattern-"+id(sourceId+"|"+title+"|"+weeks+"|"+weekday+"|"+periods+"|"+b.termKey))
                    .put("origin","courses").put("sourceId",sourceId).put("termKey",b.termKey).put("title",title).put("weekday",weekday)
                    .put("weeks",weeks).put("periods",periods).put("location",text(row,"cdmc","jxdd")).put("teacher",text(row,"xm","jsxx"));
            b.patterns.put(pattern);
        }
        JSONArray expanded=expand(b.patterns,term);for(int i=0;i<expanded.length();i++)b.events.put(expanded.getJSONObject(i));return b;
    }
    static SortedSet<Integer> numbers(String raw,int max){
        SortedSet<Integer> result=new TreeSet<>();
        for(String part:raw.split("[,，、;；]+")){
            boolean odd=part.contains("单"),even=part.contains("双");
            Matcher m=Pattern.compile("(\\d+)(?:\\s*[-~～—]\\s*(\\d+))?").matcher(part);
            while(m.find()){int from=Integer.parseInt(m.group(1)),to=m.group(2)==null?from:Integer.parseInt(m.group(2));if(to<from||to-from>100)continue;
                for(int n=from;n<=to;n++)if(n>=1&&n<=max&&(!odd||n%2==1)&&(!even||n%2==0))result.add(n);}
        }
        return result;
    }
    static JSONArray expand(JSONArray patterns,JSONObject term) throws Exception {
        JSONArray out=new JSONArray();if(!term.optBoolean("confirmed",false))return out;
        LocalDate monday;try{monday=LocalDate.parse(term.optString("weekOneMonday"));if(monday.getDayOfWeek()!=DayOfWeek.MONDAY)return out;}catch(Exception e){return out;}
        for(int i=0;i<patterns.length();i++){
            JSONObject p=patterns.getJSONObject(i);if(!p.optString("termKey").equals(termKey(term)))continue;
            SortedSet<Integer> periods=numbers(p.optString("periods"),18);if(periods.isEmpty())continue;
            String[] clock=periodClock(periods.first(),periods.last(),term);
            for(int week:numbers(p.optString("weeks"),40)){
                LocalDate date=monday.plusWeeks(week-1).plusDays(p.optInt("weekday")-1);
                // Use explicit user-confirmed calendar overrides; no hard-coded holiday assumptions.
                JSONObject overrides=term.optJSONObject("dateOverrides");
                if(overrides!=null&&overrides.has(date.toString())){String mapped=overrides.optString(date.toString());if(mapped.isEmpty())continue;try{date=LocalDate.parse(mapped);}catch(Exception e){continue;}}
                JSONObject e=event("course-"+id(p.optString("id")+"|"+date),"courses","class",p.optString("title"),p.optString("location"));
                e.put("patternId",p.optString("id")).put("hidden",p.optBoolean("hidden",false)).put("termKey",p.optString("termKey")).put("sourceId",p.optString("sourceId")).put("date",date.toString()).put("timeText","第"+p.optString("periods")+"节 · 第"+week+"周");
                if(clock!=null){e.put("startsAt",at(date,clock[0])).put("endsAt",at(date,clock[1])).put("timeConfirmed",true);}else e.put("timeConfirmed",false);
                out.put(e);
            }
        }
        return out;
    }
    static String[] periodClock(int first,int last,JSONObject term){
        JSONObject custom=term.optJSONObject("periodTimes");
        String[] starts={"08:00","08:55","10:00","10:55","12:00","12:55","14:00","14:55","16:00","16:55","18:00","18:55"};
        String[] ends={"08:45","09:40","10:45","11:40","12:45","13:40","14:45","15:40","16:45","17:40","18:45","19:40"};
        String a=custom==null?"":custom.optString("start"+first),z=custom==null?"":custom.optString("end"+last);
        if(a.isEmpty()&&first>=1&&first<=12)a=starts[first-1];
        if(z.isEmpty()&&last>=1&&last<=12)z=ends[last-1];
        if(first==11&&last==13&&z.isEmpty())z="20:20";
        try{if(a.isEmpty()||z.isEmpty()||!LocalTime.parse(z).isAfter(LocalTime.parse(a)))return null;return new String[]{a,z};}catch(Exception e){return null;}
    }
    static String at(LocalDate date,String clock){return date.atTime(LocalTime.parse(clock)).atZone(CN).toInstant().toString();}
    static JSONObject event(String id,String origin,String kind,String title,String location) throws Exception {return new JSONObject().put("id",id).put("origin",origin).put("kind",kind).put("title",title).put("location",location).put("status","active").put("timeConfirmed",false);}
    static String[] times(String raw){Matcher m=Pattern.compile("(\\d{1,2}:\\d{2})(?::\\d{2})?").matcher(raw);List<String> list=new ArrayList<>();while(m.find()){String c=m.group(1);if(c.charAt(1)==':')c="0"+c;list.add(c);}return list.size()>=2?new String[]{list.get(0),list.get(1)}:null;}
    static LocalDate date(String raw){Matcher m=Pattern.compile("(20\\d{2})[-/.年](\\d{1,2})[-/.月](\\d{1,2})").matcher(raw);try{return m.find()?LocalDate.of(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3))):null;}catch(Exception e){return null;}}
    static void setTime(JSONObject e,String dateTime) throws Exception {
        LocalDate d=date(dateTime);String[] clock=times(dateTime);e.put("timeText",clean(dateTime));
        if(d!=null)e.put("date",d.toString());
        if(d!=null&&clock!=null)try{String a=at(d,clock[0]),z=at(d,clock[1]);if(Instant.parse(z).isAfter(Instant.parse(a)))e.put("startsAt",a).put("endsAt",z).put("timeConfirmed",true);}catch(Exception ignored){}
    }
    static Batch exams(JSONArray items,JSONObject term) throws Exception {
        Batch b=new Batch("exams");b.termKey=termKey(term);
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);if(row==null)continue;
            String title=text(row,"kcmc","ksmc");if(title.isEmpty()){b.partial=true;continue;}
            String when=text(row,"kssj"),source=text(row,"jxbmc","kch","sjbh");
            JSONObject e=event("exam-"+id(source+"|"+title+"|"+b.termKey),"exams","exam",title,text(row,"cdmc","jxdd","cdjc"));
            e.put("termKey",b.termKey).put("sourceId",source);setTime(e,when);b.events.put(e);
        }
        return b;
    }
    static Batch venues(JSONArray rows) throws Exception {return VenueData.parse(rows);}
    static List<JSONObject> chaoxingCourses(JSONObject root) throws Exception {
        JSONArray list=root.optJSONArray("channelList");if(list==null)throw new IllegalStateException("学习通课程结构有变化，请重新登录后重试。");
        List<JSONObject> result=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            JSONObject row=list.optJSONObject(i);if(row==null||!"100000002".equals(row.optString("cataid")))continue;
            JSONObject content=row.optJSONObject("content");if(content==null)continue;JSONObject info=content.optJSONObject("course");JSONArray data=info==null?null:info.optJSONArray("data");
            JSONObject c=data==null?null:data.optJSONObject(0);if(c==null)continue;
            if(content.optInt("isFiled",0)==1)continue;
            String id=text(c,"id"),clazz=text(row,"key");if(id.isEmpty()||clazz.isEmpty())continue;
            result.add(new JSONObject().put("id",id).put("classId",clazz).put("cpi",text(row,"cpi")).put("title",text(content,"name")));
        }
        return result;
    }
    static String attr(String tag,String key){Matcher m=Pattern.compile("(?is)\\b"+Pattern.quote(key)+"\\s*=\\s*([\"'])(.*?)\\1").matcher(tag);return m.find()?clean(m.group(2)):"";}
    static String hidden(String html,String key){Matcher m=Pattern.compile("(?is)<input\\b[^>]*>").matcher(html);while(m.find()){String tag=m.group();if(attr(tag,"id").equals(key)||attr(tag,"name").equals(key))return attr(tag,"value");}return "";}
    static String absoluteDeadline(String html){
        // Prefer a labelled visible deadline. Conflicting timestamps remain unconfirmed.
        String s=clean(html).replace('：',':').replaceAll("(?<=\\d)日"," ").replace('年','-').replace('月','-');
        String full="(20\\d{2}[-/.]\\d{1,2}[-/.]\\d{1,2}[ T]+\\d{1,2}:\\d{2})(?::\\d{2})?";
        Matcher year=Pattern.compile("(作答时间|提交时间|截止时间|截至时间|结束时间|截止日期|截止|截至)\\s*(?:[（(]北京时间[）)])?\\s*[:为]?\\s*"+full+"(?:\\s*(?:至|到|~|～|—+|-+)\\s*"+full+")?").matcher(s);
        Set<String> dates=new HashSet<>();
        while(year.find()){
            if(year.group(3)==null&&(year.group(1).equals("作答时间")||year.group(1).equals("提交时间")))continue;
            String stamp=year.group(3)==null?year.group(2):year.group(3);
            LocalDate d=date(stamp);Matcher clock=Pattern.compile("(\\d{1,2}:\\d{2})").matcher(stamp);
            try{if(d!=null&&clock.find())dates.add(at(d,(clock.group(1).charAt(1)==':'?"0":"")+clock.group(1)));}catch(Exception ignored){}
        }
        if(!dates.isEmpty())return dates.size()==1?dates.iterator().next():"";
        Matcher epoch=Pattern.compile("(?i)(?<![a-zA-Z])(?:endTimeStamp|end-?time|workEndTime|deadline)[\"']?\\s*[:=]\\s*[\"']?(\\d{13}|\\d{10})(?!\\d)").matcher(html);
        while(epoch.find())try{long stamp=Long.parseLong(epoch.group(1));if(stamp<10_000_000_000L)stamp*=1000;if(stamp>946684800000L&&stamp<4102444800000L)dates.add(Instant.ofEpochMilli(stamp).toString());}catch(Exception ignored){}
        return dates.size()==1?dates.iterator().next():"";
    }
    // Some Chaoxing pages omit the year. Retain their exact month, day and clock.
    static String shortDeadline(String html){
        String s=clean(html).replace('：',':').replace('月','-').replace('日',' ');
        Matcher m=Pattern.compile("(?:截止时间|截至时间|结束时间|截止|截至)\\s*[:为]?\\s*(\\d{1,2})[-./](\\d{1,2})\\s+(\\d{1,2}):(\\d{2})(?!\\d)").matcher(s);
        Set<String> options=new HashSet<>();
        while(m.find())try{
            MonthDay md=MonthDay.of(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)));
            LocalTime t=LocalTime.of(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(4)));
            options.add(md.toString().substring(2)+" "+t);
        }catch(Exception ignored){}
        return options.size()==1?options.iterator().next():"";
    }
    static void detailTime(JSONObject item,String page,long readAt)throws Exception{
        String exact=absoluteDeadline(page);
        String partial=shortDeadline(page);
        // Chaoxing omits the year for this calendar year. Do not roll expired items forward.
        if(exact.isEmpty()&&!partial.isEmpty()){
            int year=Instant.ofEpochMilli(readAt).atZone(CN).getYear();
            try{
                exact=LocalDateTime.parse(year+"-"+partial.replace(' ','T')).atZone(CN).toInstant().toString();
            }catch(DateTimeException badDate){
                item.remove("estimatedDueAt");item.remove("estimateReadAt");
                item.put("partialDeadline",partial).put("deadlineNote","请在学习通核对年份和日期");
            }
        }
        if(!exact.isEmpty()){
            item.put("dueAt",exact);
            for(String key:new String[]{"estimatedDueAt","estimateReadAt","deadlineNote","partialDeadline"})item.remove(key);
        }
    }
    // Use one clock for the entire list. A countdown is never a confirmed dueAt.
    private static final Pattern LEFT=Pattern.compile(
        "(?:剩余(?:时间)?|距离?截止(?:时间)?(?:还剩)?|倒计时)[:：]?(?:(\\d{1,3})天)?(?:(\\d{1,5})小时)?(\\d{1,2})分(?:钟)?(?!\\d{1,2}小时)");
    static String estimate(String row,long readAt){
        String text=clean(row).replaceAll("[\\s\\u00a0\\u3000]+","");
        if(text.matches(".*(?:限时|作答时长|答题剩余|作答剩余|剩余答题|剩余作答|考试倒计时).*"))return "";
        Matcher m=LEFT.matcher(text);long duration=0;
        while(m.find()){
            long d=m.group(1)==null?0:Long.parseLong(m.group(1)),h=m.group(2)==null?0:Long.parseLong(m.group(2)),min=Long.parseLong(m.group(3));
            long total=d*1440+h*60+min;
            if(min>59||d>0&&h>=24||total<=0||total>366*1440||duration!=0&&duration!=total)return "";
            duration=total;
        }
        return duration==0?"":Instant.ofEpochMilli((readAt/60000+duration)*60000).toString();
    }
    static JSONArray assignments(String html,JSONObject course) throws Exception {
        return assignments(html,course,System.currentTimeMillis());
    }
    static JSONArray assignments(String html,JSONObject course,long readAt) throws Exception {
        if(html.contains("用户登录")||html.contains("没有此页面访问权限")||html.contains("请先登录"))throw new IllegalStateException("学习通作业读取未获授权。");
        Matcher li=Pattern.compile("(?is)<li\\b([^>]*)>(.*?)</li>").matcher(html);JSONArray out=new JSONArray();int recognized=0;
        while(li.find()){
            String tag=li.group(1),block=li.group(2);if(!attr(tag,"onclick").contains("goTask")&&!attr(tag,"data").matches("(?is).*(?:work(?:%2[Ff]|/)(?:task|view|dowork)).*"))continue;
            String rawId=attr(tag,"data1"),link=attr(tag,"data");
            String decodedLink=ChaoxingData.link(link);
            Matcher title=Pattern.compile("(?is)<p\\b[^>]*>(.*?)</p>").matcher(block);String name=title.find()?clean(title.group(1)):"作业";
            if(rawId.isEmpty()){Matcher work=Pattern.compile("(?i)[?&](?:workId|workid|taskId|workansId)=([a-zA-Z0-9_-]+)").matcher(decodedLink);if(!work.find()){throw new IllegalStateException("部分作业缺少稳定标识，原有记录已保留。");}rawId=work.group(1);}
            if(rawId.isEmpty())continue;recognized++;
            String status="";
            Matcher state=Pattern.compile("未做|未交|未提交|已做|已交|已提交|待批阅|已批阅|已完成|被打回").matcher(clean(block).replaceFirst(Pattern.quote(name),""));
            if(state.find())status=state.group();
            boolean done=status.matches(".*(已做|已交|已提交|待批阅|已批阅|已完成).*")&&!status.contains("未");
            JSONObject item=new JSONObject().put("id","chaoxing-"+id(course.optString("id")+"|"+course.optString("classId")+"|"+rawId))
                    .put("source","chaoxing").put("campusOrigin","chaoxing").put("sourceId",rawId).put("sourceCourseId",course.optString("id")+":"+course.optString("classId"))
                    .put("title",name).put("courseOrGroup",course.optString("title")).put("dueAt",absoluteDeadline(li.group())).put("sourceCompleted",done)
                    .put("completed",done).put("completedAt",JSONObject.NULL).put("scheduledToday",false).put("sourceStatus",status).put("sourceMissing",false);
            if(!done&&item.optString("dueAt").isEmpty()){
                String estimate=estimate(clean(block).replaceFirst(Pattern.quote(name),""),readAt);
                if(!estimate.isEmpty())item.put("estimatedDueAt",estimate).put("estimateReadAt",Instant.ofEpochMilli(readAt).toString());
            }
            if(!done&&item.optString("dueAt").isEmpty()&&!shortDeadline(block).isEmpty())detailTime(item,block,readAt);
            if(!decodedLink.isEmpty())item.put("readUrl",decodedLink).put("url","https://i.chaoxing.com");
            out.put(item);
        }
        if(recognized==0&&!html.matches("(?s).*(暂无作业|没有作业|暂无数据|class=[\"']empty[\"']).*"))throw new IllegalStateException("作业页面无法识别，原有记录已保留。");
        return out;
    }
    static JSONObject merge(JSONObject current,Batch batch,JSONObject term,long now) throws Exception {
        if(batch.term!=null)term=batch.term;
        JSONObject root=new JSONObject(current.toString());
        // Store the complete semester separately. Only early classes go into campusEvents.
        if("courses".equals(batch.source)){
            Map<String,JSONObject> rows=new LinkedHashMap<>();
            JSONArray prior=root.optJSONArray("supportCourses");
            if(batch.partial&&prior!=null)for(int i=0;i<prior.length();i++){
                JSONObject p=prior.getJSONObject(i);
                if(batch.termKey.equals(p.optString("termKey")))rows.put(p.optString("id"),p);
            }
            for(int i=0;i<batch.patterns.length();i++){
                JSONObject p=new JSONObject(batch.patterns.getJSONObject(i).toString());
                p.remove("teacher");p.remove("location");p.remove("sourceId");rows.put(p.optString("id"),p);
            }
            JSONArray full=new JSONArray();for(JSONObject p:rows.values())full.put(p);
            root.put("supportCourses",full);
        }
        EarlyClasses.limit(batch);
        EarlyClasses.normalize(root);
        ImportReview.normalize(root);
        if(batch.source.equals("courses")){
            JSONArray patterns=new JSONArray();JSONArray old=root.optJSONArray("campusCoursePatterns");if(old!=null)for(int i=0;i<old.length();i++){JSONObject p=old.getJSONObject(i);if(batch.partial||!batch.termKey.equals(p.optString("termKey")))patterns.put(p);}
            Map<String,JSONObject> previousPatterns=new HashMap<>();if(old!=null)for(int i=0;i<old.length();i++)previousPatterns.put(old.getJSONObject(i).optString("id"),old.getJSONObject(i));
            Set<String> seen=new HashSet<>();JSONArray dedup=new JSONArray();for(int i=0;i<batch.patterns.length();i++){JSONObject p=new JSONObject(batch.patterns.getJSONObject(i).toString()),prior=previousPatterns.get(p.optString("id"));if(prior!=null&&prior.optBoolean("hidden"))p.put("hidden",true);seen.add(p.optString("id"));dedup.put(p);}for(int i=0;i<patterns.length();i++)if(seen.add(patterns.getJSONObject(i).optString("id")))dedup.put(patterns.getJSONObject(i));
            root.put("campusCoursePatterns",dedup).put("campusTerm",term);
        }
        if(!batch.source.equals("chaoxing")){
            JSONArray old=root.optJSONArray("campusEvents"),next=new JSONArray();Set<String> ids=new HashSet<>();
            Map<String,JSONObject> previousEvents=new HashMap<>();if(old!=null)for(int i=0;i<old.length();i++)previousEvents.put(old.getJSONObject(i).optString("id"),old.getJSONObject(i));
            for(int i=0;i<batch.events.length();i++){
                JSONObject e=new JSONObject(batch.events.getJSONObject(i).toString()),previous=previousEvents.get(e.optString("id"));
                if(e.optBoolean("venueIncomplete")&&previous!=null&&ImportReview.exact(previous)
                    &&previous.optString("sourceStatus").equals(e.optString("sourceStatus"))
                    &&(e.optString("date").isEmpty()||e.optString("date").equals(previous.optString("date")))
                    &&(e.optString("startsAt").isEmpty()||e.optString("startsAt").equals(previous.optString("startsAt"))&&e.optString("endsAt").equals(previous.optString("endsAt")))
                    &&(e.optString("title").isEmpty()||e.optString("title").equals(previous.optString("title"))
                        ||(e.optBoolean("venueProjectMissing")&&!e.optString("venueBase").isEmpty()
                            &&e.optString("venueBase").equals(previous.optString("venueBase"))
                            &&!previous.optBoolean("venueProjectMissing")))){
                    // A temporary detail outage doesn't erase the last complete, matching snapshot.
                    e=new JSONObject(previous.toString()).put("venueIncomplete",true);
                }else ImportReview.prepare(e,previous,now);
                if(previous!=null){
                    for(String key:new String[]{"completed","completedAt","hidden","scheduledToday","scheduledForDate","scheduledAt"})if(previous.has(key))e.put(key,previous.opt(key));
                    if(!ImportReview.imported(e)&&previous.optBoolean("userConfirmed")&&previous.optString("startsAt").equals(e.optString("startsAt"))&&previous.optString("endsAt").equals(e.optString("endsAt"))&&previous.optString("sourceStatus").equals(e.optString("sourceStatus"))&&!"cancelled".equals(e.optString("status")))e.put("userConfirmed",true).put("status","active");
                }
                JSONArray patterns=root.optJSONArray("campusCoursePatterns");if(patterns!=null)for(int n=0;n<patterns.length();n++){JSONObject p=patterns.getJSONObject(n);if(p.optString("id").equals(e.optString("patternId"))&&p.optBoolean("hidden"))e.put("hidden",true);}
                ids.add(e.optString("id"));next.put(e);
            }
            if(old!=null)for(int i=0;i<old.length();i++){
                JSONObject e=old.getJSONObject(i);if(ids.contains(e.optString("id")))continue;
                boolean same=batch.source.equals(e.optString("origin"))&&(!batch.source.equals("courses")&&!batch.source.equals("exams")||batch.termKey.equals(e.optString("termKey")));
                boolean retained=("venues".equals(batch.source)||"exams".equals(batch.source))&&"active".equals(e.optString("status"))&&!ImportReview.pending(e)&&ReminderPlan.parseTime(e.optString("endsAt"))<now;
                if(retained||!same||batch.partial||batch.events.length()==0&&!batch.source.equals("courses"))next.put(e);
            }
            root.put("campusEvents",next);
        }else{
            JSONArray old=root.optJSONArray("ddlItems"),next=new JSONArray();Map<String,JSONObject> byId=new HashMap<>();
            if(old!=null)for(int i=0;i<old.length();i++)byId.put(old.getJSONObject(i).optString("id"),old.getJSONObject(i));
            for(int i=0;i<batch.ddls.length();i++){
                JSONObject item=new JSONObject(batch.ddls.getJSONObject(i).toString()),previous=byId.remove(item.optString("id"));item.remove("readUrl");
                ImportReview.prepare(item,previous,now);
                if(previous!=null){
                    if(!item.has("partialDeadline")&&!item.has("estimatedDueAt")&&item.optString("dueAt").isEmpty()&&!previous.optString("dueAt").isEmpty())item.put("dueAt",previous.optString("dueAt"));
                    if(!item.optBoolean("sourceCompleted")&&previous.optBoolean("completed")&&!previous.optBoolean("sourceCompleted"))item.put("completed",true).put("completedAt",previous.opt("completedAt"));
                    for(String key:new String[]{"scheduledAt","scheduledForDate"})if(previous.has(key))item.put(key,previous.opt(key));
                    item.put("scheduledToday",previous.optBoolean("scheduledToday",false)).put("hidden",previous.optBoolean("hidden",false));
                }
                if(item.optBoolean("completed")&&item.isNull("completedAt"))item.put("completedAt",Instant.ofEpochMilli(now).toString());
                next.put(item);
            }
            for(JSONObject item:byId.values()){
                if("chaoxing".equals(item.optString("campusOrigin"))&&batch.successfulCourses.contains(item.optString("sourceCourseId")))item=new JSONObject(item.toString()).put("sourceMissing",true);
                next.put(item);
            }
            root.put("ddlItems",next);
        }
        EarlyClasses.normalize(root);
        ImportReview.normalize(root);
        return root.put("updatedAt",Instant.ofEpochMilli(now).toString());
    }
    /** Local actions use the same rows as ordinary todos and survive the next source read. */
    static JSONObject changeItem(JSONObject current,String id,String action,long now)throws Exception {
        if(!Arrays.asList("toggle","delete","schedule_today","clear_completed").contains(action))return null;
        JSONObject root=new JSONObject(current.toString());boolean found=action.equals("clear_completed");
        for(String field:new String[]{"campusEvents","campusCoursePatterns"}){
            JSONArray list=root.optJSONArray(field);if(list==null)continue;
            for(int i=0;i<list.length();i++){
                JSONObject e=list.getJSONObject(i);boolean pattern=field.equals("campusCoursePatterns");
                if(action.equals("clear_completed")){if(!pattern&&e.optBoolean("completed"))e.put("hidden",true);continue;}
                if(!id.equals(e.optString("id")))continue;found=true;
                if(ImportReview.pending(e)&&(action.equals("toggle")||action.equals("schedule_today")))return null;
                if(action.equals("delete")){
                    e.put("hidden",true);
                    if(pattern){JSONArray events=root.optJSONArray("campusEvents");if(events!=null)for(int n=0;n<events.length();n++){JSONObject event=events.getJSONObject(n);if(id.equals(event.optString("patternId")))event.put("hidden",true);}}
                }else if(pattern)return null;
                else if(action.equals("toggle")){
                    boolean done=!e.optBoolean("completed",false);e.put("completed",done).put("completedAt",done?Instant.ofEpochMilli(now).toString():JSONObject.NULL);
                    JSONObject profile=root.optJSONObject("profile");if(done&&profile!=null&&profile.optBoolean("ddlDeleteOnComplete",false))e.put("hidden",true);
                }else if(action.equals("schedule_today")&&!e.optBoolean("completed")){
                    String today=Instant.ofEpochMilli(now).atZone(CN).toLocalDate().toString();boolean was=e.optBoolean("scheduledToday")&&today.equals(e.optString("scheduledForDate"));
                    e.remove("scheduledAt");e.put("scheduledToday",!was).put("scheduledForDate",today);
                }
            }
        }
        return found?root.put("updatedAt",Instant.ofEpochMilli(now).toString()):null;
    }

}
