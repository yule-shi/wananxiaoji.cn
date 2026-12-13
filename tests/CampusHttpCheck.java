package com.sjtu.wananxiaoji;
import javax.net.ssl.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.cert.Certificate;
import java.util.*;
import org.json.*;

/** The actual transport runs against canned HTTPS connections, never student accounts. */
public class CampusHttpCheck {
    static final List<Fake> requests=new ArrayList<>();
    static final Map<String,String> replies=new HashMap<>();
    static final Map<String,Map<String,List<String>>> responseHeaders=new HashMap<>();
    static int asserts;
    static void check(boolean b,String message){asserts++;if(!b)throw new AssertionError(message);}
    static class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream body=new ByteArrayOutputStream();
        Fake(URL url){super(url);requests.add(this);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "mock";}public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
        public OutputStream getOutputStream(){return body;}
        String response(){return replies.getOrDefault(url.getHost()+url.getPath(),"UNEXPECTED");}
        public int getResponseCode(){return response().startsWith("REDIRECT:")?302:response().equals("DENIED")?403:200;}
        public String getHeaderField(String key){return key.equalsIgnoreCase("Location")&&response().startsWith("REDIRECT:")?response().substring(9):null;}
        public Map<String,List<String>> getHeaderFields(){return responseHeaders.getOrDefault(url.getHost()+url.getPath(),Collections.emptyMap());}
        public InputStream getInputStream(){return new ByteArrayInputStream(response().getBytes(StandardCharsets.UTF_8));}
    }
    public static void main(String[] args)throws Exception {
        URL.setURLStreamHandlerFactory(protocol->protocol.equals("https")?new URLStreamHandler(){protected URLConnection openConnection(URL url){return new Fake(url);}}:null);
        JSONObject cookies=new JSONObject().put("i.sjtu.edu.cn","school=fixture").put("sports.sjtu.edu.cn","venue=fixture").put("sso.chaoxing.com","cx=sso").put("mooc1-api.chaoxing.com","cx=mobile").put("mooc1.chaoxing.com","cx=web");
        CampusHttp client=new CampusHttp(cookies);JSONObject term=new JSONObject().put("year",2026).put("semester","3");
        replies.put("i.sjtu.edu.cn/kbcx/xskbcx_cxXsgrkb.html","{\"kbList\":[]}");
        check(client.read("courses",term).count()==0,"Known empty timetable is accepted");
        Fake req=requests.get(0);
        check(req.getRequestMethod().equals("POST")&&req.body.toString("UTF-8").contains("xnm=2026")&&req.body.toString("UTF-8").contains("xqm=3"),"Exact read form, including chosen term");
        check(req.getRequestProperty("Cookie").equals("school=fixture"),"School cookie only on school host");
        replies.put("i.sjtu.edu.cn/kwgl/kscx_cxXsksxxIndex.html","{\"items\":[],\"totalPage\":0}");
        check(client.read("exams",term).count()==0,"Actual teaching web exam endpoint");
        replies.put("sports.sjtu.edu.cn/venue/personal/personalOrderlist","{\"records\":[],\"pages\":0}");
        check(client.read("venues",term).count()==0,"Existing venue orders only");
        check(requests.get(2).getRequestProperty("Cookie").equals("venue=fixture"),"Venue cookie is separate");
        replies.put("sso.chaoxing.com/apis/login/userLogin4Uname.do","{\"result\":true}");
        replies.put("mooc1-api.chaoxing.com/mycourse/backclazzdata","{\"channelList\":[{\"cataid\":\"100000002\",\"key\":\"cl\",\"cpi\":\"cp\",\"content\":{\"name\":\"合成课\",\"course\":{\"data\":[{\"id\":\"c\"}]}}}]}");
        replies.put("mooc1.chaoxing.com/visit/stucoursemiddle","<input id='workEnc' value='signed-work'><input id='enc' value='signed-course'>");
        replies.put("mooc1.chaoxing.com/mooc2/work/list","<li onclick='goTask(this)' data1='stable' data='https%3A%2F%2Fmooc1.chaoxing.com%2Fwork%2Fdetail%3FworkId%3D42%26enc%3Dsecret-fixture'><p>合成作业</p><span>未做</span></li>");
        replies.put("mooc1.chaoxing.com/work/detail","截止时间 2026-12-20 23:59");
        String visible="<li onclick='goTask(this)' data1='2' data='/work/detail?courseId=c&amp;classId=cl&amp;workId=2'><p>模拟作业</p><span>未交</span><div>剩余621小时10分钟</div></li>";
        JSONObject result=ChaoxingData.fromListHtml(visible,client,CountdownCheck.NOW).ddls.getJSONObject(0);
        check(result.optString("dueAt").equals("2026-12-20T15:59:00Z")&&!result.has("estimatedDueAt")&&!result.has("readUrl"),"Page route reads exact detail before using estimate");
        replies.put("mooc1.chaoxing.com/work/detail","<html>请先登录</html>");
        result=ChaoxingData.fromListHtml(visible,client,CountdownCheck.NOW).ddls.getJSONObject(0);
        check(result.optString("estimatedDueAt").equals("2027-01-08T02:51:00Z")&&!result.has("readUrl"),"Unavailable detail leaves only estimate");
        replies.put("mooc1.chaoxing.com/work/detail","截止时间 2026-12-20 23:59");
        CampusData.Batch batch=client.read("chaoxing",term);
        check(batch.ddls.length()==1&&batch.successfulCourses.contains("c:cl"),"Verified login and per-course read");
        check(batch.ddls.getJSONObject(0).getString("dueAt").equals("2026-12-20T15:59:00Z"),"Read detail to get exact deadline");
        check(!batch.ddls.toString().contains("secret-fixture")&&!batch.ddls.toString().contains("readUrl"),"Internal signed URL absent from returned records");
        check(requests.stream().filter(r->r.getURL().getHost().equals("sso.chaoxing.com")).allMatch(r->r.getRequestProperty("Cookie").equals("cx=sso")),"Per-domain Chaoxing cookies");
        check(requests.stream().anyMatch(r->r.getURL().getPath().equals("/mooc2/work/list")&&r.getURL().getQuery().contains("enc=signed-work")&&r.getURL().getQuery().contains("stuenc=signed-course")),"Uses the correct homework signature");
        check(requests.stream().filter(r->r.getURL().getHost().endsWith("chaoxing.com")).allMatch(r->r.getRequestMethod().equals("GET")),"No homework submission or completion calls");
        boolean failed=false;try{client.get("https://evil.example/read");}catch(IOException e){failed=true;}check(failed,"Foreign read host rejected before request");
        replies.put("i.sjtu.edu.cn/redirect","REDIRECT:https://sports.sjtu.edu.cn/finish");replies.put("sports.sjtu.edu.cn/finish","done");client.get("https://i.sjtu.edu.cn/redirect");
        check(requests.get(requests.size()-1).getRequestProperty("Cookie").equals("venue=fixture"),"Redirect never forwards school credentials to another host");
        replies.put("i.sjtu.edu.cn/redirect","REDIRECT:https://jaccount.sjtu.edu.cn/jaccount/jalogin");failed=false;try{client.get("https://i.sjtu.edu.cn/redirect");}catch(IOException e){failed=true;}check(failed,"Login redirect reports failure");
        replies.put("sso.chaoxing.com/apis/login/userLogin4Uname.do","{\"result\":false}");
        check(client.read("chaoxing",term).ddls.length()==1,"An obsolete SSO probe cannot veto an actually authorized course and assignment read");
        replies.put("mooc1-api.chaoxing.com/mycourse/backclazzdata","<html>用户登录</html>");failed=false;try{client.read("chaoxing",term);}catch(IOException e){failed=true;}check(failed,"Cookies without actual course data do not count as a verified connection");
        replies.put("i.chaoxing.com/base","<div id='siteName'>合成学校</div><div aria-label='账号：合成用户'></div><script>var uid='10';var fid='77';</script>");
        replies.put("mooc2-ans.chaoxing.com/mooc2-ans/visit/courselistdata","<a href='/visit/stucoursemiddle?courseid=c&amp;clazzid=cl&amp;cpi=cp'><span class='course-name' title='合成网页课程'>合成网页课程</span></a>");
        responseHeaders.put("mooc1.chaoxing.com/visit/stucoursemiddle",Map.of("Set-Cookie",List.of("cx=renewed; Path=/; Secure; HttpOnly")));
        ArrayList<String> stages=new ArrayList<>();CampusHttp webClient=new CampusHttp(cookies,stages::add);int beforeWeb=requests.size();
        CampusData.Batch web=webClient.read("chaoxing",term);
        check(web.ddls.length()==1&&web.ddls.getJSONObject(0).optString("courseOrGroup").equals("合成网页课程"),"Desktop private courses and signed assignments succeed despite rejected legacy probe");
        check(requests.subList(beforeWeb,requests.size()).stream().noneMatch(r->r.getURL().getHost().equals("sso.chaoxing.com")),"Legacy login probe is no prerequisite for verified website data");
        check(requests.subList(beforeWeb,requests.size()).stream().anyMatch(r->r.getURL().getPath().endsWith("courselistdata")&&r.getURL().getQuery().contains("courseFid=77")),"Only owner school fid used, no hardcoded institution");
        check(requests.subList(beforeWeb,requests.size()).stream().filter(r->r.getURL().getPath().equals("/mooc2/work/list")).allMatch(r->r.getRequestProperty("Cookie").contains("cx=renewed")),"Set-Cookie renewal carried into real transport's next read");
        check(webClient.session().toString().contains("cx=renewed"),"Successful transport exports renewed session");
        check(stages.size()>=3&&stages.get(2).contains("作业"),"Progress identifies auth, course and assignment stages");
        cookies.put("_academicRoute","study").put("j.sjtu.edu.cn","study=session-fixture");
        replies.put("j.sjtu.edu.cn/app/stu/school/calendar/info","{\"errno\":\"0\",\"data\":{\"year\":\"2026-2027\",\"semester\":\"1\"}}");
        JSONObject sample=StudyAtSjtuCheck.payload(new JSONArray().put(StudyAtSjtuCheck.lesson("s1","1-2周","",1,2)));
        replies.put("j.sjtu.edu.cn/app/stu/school/semester/calendar",new JSONObject().put("errno","0").put("data",sample.getJSONArray("calendar")).toString());
        replies.put("j.sjtu.edu.cn/app/stu/lesson/listBySemester",new JSONObject().put("errno","0").put("data",sample.getJSONArray("rows")).toString());
        CampusData.Batch study=client.read("courses",term);
        check(study.events.length()==2&&study.term.optBoolean("confirmed"),"Primary route reads whole-semester lessons and actual school calendar");
        check(requests.stream().filter(r->r.getURL().getHost().equals("j.sjtu.edu.cn")).allMatch(r->r.getRequestMethod().equals("GET")&&r.getRequestProperty("Cookie").equals("study=session-fixture")),"Study route uses its own path-scoped session and read-only requests");
        replies.put("j.sjtu.edu.cn/app/stu/exam/semester/list",new JSONObject().put("errno","0").put("data",new JSONObject().put("期末考试",new JSONArray())).toString());
        check(client.read("exams",term).events.length()==0,"Recognized empty Study exam grouping is not an auth failure");
        check(requests.stream().anyMatch(r->r.getURL().getPath().equals("/app/stu/exam/semester/list")&&r.getURL().getQuery().contains("year=2026-2027")&&r.getURL().getQuery().contains("semester=1")),"Official server semester query, no guessed app endpoint");
        System.out.println("PASS actual campus transport with synthetic HTTPS responses: "+asserts+" assertions; read-only operations, login verification, signature flow and cookie boundaries");
    }
}
