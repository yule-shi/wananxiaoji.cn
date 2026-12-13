package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.Instant;
public class CountdownCheck {
    static int n;
    static final long NOW=Instant.parse("2026-12-13T05:41:37Z").toEpochMilli();
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    static CampusData.Batch list(String status,String clock,long time)throws Exception{
        return ChaoxingData.fromListHtml("<li onclick='goTask(this)' data1='aa' data='/work/detail?courseId=1&amp;classId=2&amp;workId=aa'><p>合成练习</p><span>"+status+" "+clock+"</span></li>",null,time);
    }
    static JSONObject first(JSONObject root){return root.getJSONArray("ddlItems").getJSONObject(0);}
    public static void main(String[] args)throws Exception{
        String a="2027-01-08T02:51:00Z",b="2026-12-27T14:06:00Z";
        check(CampusData.estimate("剩余621小时10分钟",NOW).equals(a),"long countdown crossing year");
        check(CampusData.estimate("<span>剩余</span> 344 小时&nbsp;25 分钟",NOW).equals(b),"nested tags");
        check(CampusData.estimate("剩余时间：14天8小时25分",NOW).equals(b),"days");
        for(String text:new String[]{"剩余0分钟","剩余12小时65分钟","剩余621小时","剩余15分钟 剩余18分钟","限时 剩余50分钟","已完成","作答剩余10分钟"})
            check(CampusData.estimate(text,NOW).isEmpty(),text);
        check(CampusData.absoluteDeadline("截止时间：2026年12月27日 22：06").equals(b),"Chinese date");
        check(CampusData.absoluteDeadline("<li data-end-time='1797778800000'>").equals(Instant.ofEpochMilli(1797778800000L).toString()),"row metadata");
        check(CampusData.absoluteDeadline("截止日期（北京时间）：2026-12-27 22:06").equals(b),"explicit date label");
        check(CampusData.absoluteDeadline("作答时间 2026-12-09 16:00").isEmpty(),"start alone");
        JSONObject done=list("已完成","剩余9小时8分钟",NOW).ddls.getJSONObject(0);
        check(done.optBoolean("completed")&&!done.has("estimatedDueAt"),"done stays done");
        JSONObject exact=list("未交","截止时间 2026-12-27 22:06 剩余621小时10分钟",NOW).ddls.getJSONObject(0);
        check(!exact.has("estimatedDueAt")&&b.equals(exact.optString("dueAt")),"explicit wins");
        JSONObject term=new JSONObject();
        JSONObject root=CampusData.merge(ImportReviewCheck.root(),list("未交","剩余621小时10分钟",NOW),term,NOW);
        JSONObject row=first(root);
        check(a.equals(row.optString("estimatedDueAt"))&&row.optString("dueAt").isEmpty()&&ImportReview.pending(row),"preview only");
        check(ReminderPlan.agenda(root.toString(),NOW).isEmpty()&&ReminderPlan.build(root.toString(),new JSONObject().put("ddlEnabled",true),NOW,CampusData.CN,0).isEmpty(),"no notifications");
        JSONObject edits=new JSONObject(row.toString()).put("dueAt","2027-01-08T02:50:00Z");
        root=ImportReview.confirm(root,row.getString("id"),edits,NOW);
        root=CampusData.merge(root,list("未交","剩余621小时0分钟",NOW+11*60000),term,NOW+11*60000);
        check(!ImportReview.pending(first(root))&&first(root).getString("dueAt").equals(edits.getString("dueAt")),"rounding preserves owner correction");
        root=CampusData.merge(root,list("未交","",NOW),term,NOW);
        check(!ImportReview.pending(first(root))&&first(root).getString("dueAt").equals(edits.getString("dueAt")),"partial refresh preserves reviewed date");
        root=CampusData.merge(root,list("未交","剩余344小时25分钟",NOW),term,NOW);
        check(ImportReview.pending(first(root))&&first(root).getString("dueAt").isEmpty()&&b.equals(first(root).optString("estimatedDueAt")),"moved reopens");
        check(!ChaoxingReader.detailUrl("https://mooc1.chaoxing.com/mooc2/work/doWork")&&!ChaoxingReader.detailUrl("https://mooc1.chaoxing.com/exam/start"),"no attempt endpoints");
        System.out.println("PASS countdown "+n+" checks");
    }
}
