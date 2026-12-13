package com.sjtu.wananxiaoji;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Read the owner's courses and assignments. A legacy SSO probe cannot veto valid web data. */
final class ChaoxingReader {
    static CampusData.Batch read(CampusHttp http)throws Exception{
        CampusData.Batch batch=new CampusData.Batch("chaoxing");
        boolean baseLogged=false,ssoLogged=false;String fid="",courseError="";
        http.stage("学习通：正在确认网页版登录状态…");
        try{String base=http.get("https://i.chaoxing.com/base");ChaoxingData.authorizedHtml(base);baseLogged=ChaoxingData.baseLogged(base);fid=ChaoxingData.fid(base);}catch(Exception ignored){}
        List<JSONObject> courses=null;
        http.stage("学习通：正在读取我的课程…");
        try{
            String query=CampusHttp.query(CampusHttp.fields("courseType","1","courseTeacherid","0","courseOrderBy","0"));
            if(!fid.isEmpty())query+="&courseFid="+fid;
            List<JSONObject> web=ChaoxingData.courses(http.get("https://mooc2-ans.chaoxing.com/mooc2-ans/visit/courselistdata?"+query));
            if(!web.isEmpty()||baseLogged)courses=web;
        }catch(Exception error){courseError=readable(error,"网页版课程暂未读到");}
        if(courses==null){
            try{ssoLogged=CampusData.object(http.get("https://sso.chaoxing.com/apis/login/userLogin4Uname.do")).optBoolean("result");}catch(Exception ignored){}
            try{
                List<JSONObject> mobile=CampusData.chaoxingCourses(CampusData.object(http.get("https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&mcode=")));
                if(!mobile.isEmpty()||baseLogged||ssoLogged)courses=mobile;
            }catch(Exception error){if(courseError.isEmpty())courseError=readable(error,"手机版课程暂未读到");}
        }
        if(courses==null)throw new IOException("学习通：尚未读到已登录的课程列表。请点「我的课程」看到本人课程后再读取；也可点「我的作业」直接导入当前列表。"+(courseError.isEmpty()?"":"（"+courseError+"）"));
        if(courses.size()>200)throw new IOException("学习通课程数量超出本轮读取范围，请使用「我的作业」导入当前列表。");
        int ok=0,fail=0;String firstError="";Set<String> seen=new HashSet<>();
        for(int n=0;n<courses.size();n++){
            if(Thread.currentThread().isInterrupted())throw new IOException("已停止读取学习通。");
            JSONObject course=courses.get(n);String courseKey=course.optString("id")+":"+course.optString("classId");
            http.stage("学习通：正在读取第 "+(n+1)+" / "+courses.size()+" 门课程的作业…");
            try{
                Map<String,String> params=CampusHttp.fields("courseid",course.optString("id"),"clazzid",course.optString("classId"),"cpi",course.optString("cpi"),"ismooc2","1","v","2");
                String middle=http.get("https://mooc1.chaoxing.com/visit/stucoursemiddle?"+CampusHttp.query(params));
                ChaoxingData.authorizedHtml(middle);
                String workEnc=CampusData.hidden(middle,"workEnc"),enc=CampusData.hidden(middle,"enc"),openc=CampusData.hidden(middle,"openc");
                JSONArray items;
                if(!workEnc.isEmpty()){
                    String list=http.get("https://mooc1.chaoxing.com/mooc2/work/list?"+CampusHttp.query(CampusHttp.fields("courseId",course.optString("id"),"classId",course.optString("classId"),"cpi",course.optString("cpi"),"ut","s","openc",openc,"enc",workEnc,"stuenc",enc,"t",String.valueOf(System.currentTimeMillis()),"isdisplaytable","2")));
                    ChaoxingData.authorizedHtml(list);items=CampusData.assignments(list,course);
                }else{
                    // Older/mobile accounts may expose their list on this read-only route.
                    String list=http.get("https://mooc1-api.chaoxing.com/mooc-ans/mooc2/work/task-list?"+CampusHttp.query(CampusHttp.fields("courseId",course.optString("id"),"classId",course.optString("classId"),"cpi",course.optString("cpi"))));
                    ChaoxingData.authorizedHtml(list);items=CampusData.assignments(list,course);
                }
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.getJSONObject(i);
                    if(seen.add(item.getString("id")))batch.ddls.put(item);
                }
                ok++;batch.successfulCourses.add(courseKey);
            }catch(Exception error){fail++;if(firstError.isEmpty())firstError=readable(error,"课程作业页面未识别");}
        }
        if(fail>0&&ok==0)throw new IOException("学习通：已读到 "+courses.size()+" 门课程，但作业读取未完成："+firstError+"。请点「我的作业」，在官方列表加载完成后再次读取。");
        if(fail>0){batch.partial=true;batch.warnings.add(fail+" 门课程的作业未读完，原有记录保留（"+firstError+"）");}
        enrich(batch,http);
        return batch;
    }
    static boolean detailUrl(String url){
        try{
            java.net.URI u=java.net.URI.create(url);
            return "https".equals(u.getScheme())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
                &&("mooc1.chaoxing.com".equals(u.getHost())||"mooc1-api.chaoxing.com".equals(u.getHost()))
                &&u.getRawPath().matches("/(?:mooc-ans/)?(?:mooc2/)?work/(?:detail|view|task)");
        }catch(Exception invalid){return false;}
    }
    static void enrich(CampusData.Batch batch,CampusHttp http)throws Exception{
        int unknown=0,estimates=0,details=0;
        long start=System.nanoTime();
        for(int i=0;i<batch.ddls.length();i++){
            JSONObject item=batch.ddls.getJSONObject(i);
            String url=item.optString("readUrl");item.remove("readUrl");
            if(item.optBoolean("completed")||!item.optString("dueAt").isEmpty())continue;
            if(Thread.currentThread().isInterrupted())throw new IOException("已停止读取学习通。");
            if(http!=null&&detailUrl(url)&&details<30&&System.nanoTime()-start<25_000_000_000L){
                details++;
                if(details==1)http.stage("学习通：正在核对作业详情中的截止时间…");
                try{
                    String page=http.workDetail(url);ChaoxingData.authorizedHtml(page);
                    CampusData.detailTime(item,page,System.currentTimeMillis());
                    if(!item.optString("dueAt").isEmpty())continue;
                }catch(Exception unavailable){if(!item.has("partialDeadline")&&!item.has("estimatedDueAt"))item.put("deadlineNote","详情未能读取，请在学习通核对截止时间");}
            }
            if(item.has("estimatedDueAt"))estimates++;
            else {unknown++;if(!item.has("deadlineNote"))item.put("deadlineNote","网页未读到完整日期或倒计时，请对照学习通填写");}
        }
        if(estimates>0)batch.warnings.add(estimates+" 项按剩余时间估算，核对后再提醒");
        if(unknown>0)batch.warnings.add(unknown+" 项未读到截止时间，请手动补全");
    }
    private static String readable(Exception e,String fallback){String s=e.getMessage();return s!=null&&s.matches("(?s).*[\\u4e00-\\u9fff].*")?s:fallback;}
}
