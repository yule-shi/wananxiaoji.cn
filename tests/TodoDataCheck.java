package com.sjtu.wananxiaoji;

import java.time.*;
import org.json.*;
public class TodoDataCheck {
    static int n;
    static void ok(boolean condition,String why){if(!condition)throw new AssertionError(why);n++;}
    static String event(String uid,String when,String title){
        return "BEGIN:VEVENT\r\nUID:"+uid+"\r\nSUMMARY:"+title+"\r\nDTSTART"+when+"\r\nEND:VEVENT\r\n";
    }
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2026-12-13T05:41:00Z").toEpochMilli();
        String base="https://oc.sjtu.edu.cn/feeds/calendars/user_example.ics";
        ok(TodoData.subscription(base).equals(base),"valid subscription");
        for(String url:new String[]{base.replace("https","http"),base.replace(".cn/",".cn.example/"),base+"#k",base+"?key",base.replace("feeds","other")}){
            boolean rejected=false;try{TodoData.subscription(url);}catch(Exception ex){rejected=true;}ok(rejected,"restricted to personal feeds");
        }
        String raw="BEGIN:VCALENDAR\r\n"+event("event-assignment-12",":20261227T140600Z","合成\r\n 作业")
            +event("event-assignment-23",";TZID=Asia/Shanghai:20270108T105100","跨年")
            +event("event-calendar-event-1",":20261227T092000Z","课程")
            +event("event-assignment-34",":20261201T010000Z","已过")
            +event("event-assignment-40",";VALUE=DATE:20270109","全天")
            +"END:VCALENDAR";
        TodoData.Rows tasks=TodoData.canvas(raw,now);
        ok(tasks.items.size()==2&&tasks.other==1&&tasks.missing==1,"no courses, past, fabricated time");
        JSONObject first=tasks.items.get(0);
        ok(first.getString("title").equals("合成作业")&&first.getString("dueAt").equals("2026-12-27T14:06:00Z"),"folded and UTC");
        ok(tasks.items.get(1).getString("dueAt").equals("2027-01-08T02:51:00Z"),"China time");
        JSONObject root=TodoData.merge(ImportReviewCheck.root(),tasks,now);
        first.put("completed",true).put("hidden",true);
        TodoData.merge(root,TodoData.canvas(raw.replace("T140600","T150600"),now),now);
        JSONArray all=root.getJSONArray("ddlItems");
        ok(all.length()==2&&all.getJSONObject(0).getBoolean("hidden")&&all.getJSONObject(0).getBoolean("completed")&&all.getJSONObject(0).getString("dueAt").contains("15:06"),"preserve owner changes and update deadline");
        ok(!root.toString().contains("/feeds/"),"no secret");
        TodoData.Rows note=TodoData.notes("[ ] 明天 18:00 合成待办\n☑ 已提交\n[x] 完成\n无时间\n2027年1月1日 09:00 新年\n今天 25:00 无效",now);
        ok(note.items.size()==4&&note.missing==2,"notes skip checked; invalid or undated stays blank");
        ok(note.items.get(0).getString("dueAt").equals("2026-12-14T10:00:00Z"),"relative");
        ok(note.items.get(2).getString("dueAt").equals("2027-01-01T01:00:00Z"),"notes absolute");
        TodoData.merge(root,note,now);TodoData.merge(root,note,now);
        ok(all.length()==6,"repeat share");
        TodoData.Rows cal=new TodoData.Rows();cal.calendarScope.add("scope");
        JSONObject single=TodoData.item(TodoData.CAL,"1/1","示例日程","2026-12-15T02:00:00Z").put("calendarKey","scope");
        cal.items.add(single);TodoData.merge(root,cal,now);
        TodoData.Rows moved=new TodoData.Rows();moved.calendarScope.add("scope");
        moved.items.add(new JSONObject(single.toString()).put("dueAt","2026-12-15T03:00:00Z"));
        TodoData.merge(root,moved,now);
        ok(all.length()==7&&all.getJSONObject(6).getString("dueAt").contains("03:00")&&!all.getJSONObject(6).optBoolean("sourceMissing"),"single calendar item moves in place");
        TodoData.Rows removed=new TodoData.Rows();removed.calendarScope.add("scope");
        TodoData.merge(root,removed,now);
        ok(all.getJSONObject(6).optBoolean("sourceMissing")&&ReminderPlan.agenda(root.toString(),now).stream().noneMatch(e->e.optString("title").equals("示例日程")),"removed entry excluded from agenda");
        JSONObject a=new JSONObject().put("estimatedDueAt","2026-12-27T14:05:00Z");
        CampusData.detailTime(a,"开始时间：11-27 09:06 截止时间：12-27 22:06 共7道题",now);
        ok(a.optString("dueAt").equals("2026-12-27T14:06:00Z")&&!a.has("estimatedDueAt"),"detail minute wins");
        a=new JSONObject();
        CampusData.detailTime(a,"开始时间：11-27 09:06 截止时间：12-27 22:06",now);
        ok(a.optString("dueAt").equals("2026-12-27T14:06:00Z"),"short date means current year");
        JSONObject earlier=new JSONObject();
        CampusData.detailTime(earlier,"截止时间：01-02 08:00",now);
        ok(earlier.getString("dueAt").equals("2026-01-02T00:00:00Z"),"past date stays in this year");
        CampusData.detailTime(earlier,"截止时间：01-02 08:00",Instant.parse("2026-12-31T16:01:00Z").toEpochMilli());
        ok(earlier.getString("dueAt").equals("2027-01-02T00:00:00Z"),"Shanghai year boundary");
        JSONObject shortRow=CountdownCheck.list("未交","截止时间：12-27 22:06",now).ddls.getJSONObject(0);
        ok(shortRow.getString("dueAt").equals("2026-12-27T14:06:00Z")&&ImportReview.pending(shortRow),"list path prefills and requires review");
        CampusData.detailTime(a,"开始时间：12-08 10:51 截止时间：2027-01-08 10:51",now);
        ok(a.getString("dueAt").equals("2027-01-08T02:51:00Z")&&!a.has("partialDeadline"),"cross year explicit");
        CampusData.Batch b=CampusData.courses(new JSONObject().put("kbList",new JSONArray().put(CampusDataCheck.course()).put(CampusDataCheck.course().put("jcs","3-4"))),CampusDataCheck.term());
        EarlyClasses.limit(b);
        ok(b.courseRows==2&&b.patterns.length()==1&&b.events.length()==4,"all rows counted before early filter");
        System.out.println("PASS "+n+" source checks");
    }
}
