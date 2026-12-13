package com.sjtu.wananxiaoji;
import org.json.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Independent parsers for the logged-in web course list and safe assignment-list fallback. */
final class ChaoxingData {
    static void authorizedHtml(String html){
        String shortText=CampusData.clean(html);
        if(html.contains("用户登录")||html.contains("请先登录")||html.contains("没有此页面访问权限")||html.contains("id=\"loginForm\""))throw new IllegalStateException("官方页面尚未给出已登录数据，请返回学习通完成登录。");
        if(shortText.length()<1600&&shortText.matches("(?s).*(人机验证|请输入验证码|访问异常|安全验证).*")||html.matches("(?is).*<title>[^<]*(验证|访问异常)[^<]*</title>.*"))throw new IllegalStateException("学习通要求人工验证，请在官方页面完成后重试。");
    }
    static boolean baseLogged(String html){return html.contains("siteName")&&(Pattern.compile("账号[：:]\\s*[^\\s\"'<>]{1,40}").matcher(html).find()||Pattern.compile("(?:var\\s+uid|[\"']uid[\"'])\\s*[:=]\\s*[\"']?[1-9]\\d*").matcher(html).find());}
    static String fid(String html){Matcher m=Pattern.compile("(?:var\\s+fid|[\"']fid[\"'])\\s*[:=]\\s*[\"']?(\\d+)").matcher(html);return m.find()?m.group(1):"";}
    static Map<String,String> parameters(String raw){
        Map<String,String> out=new HashMap<>();try{URI u=URI.create(raw);String q=u.getRawQuery();if(q!=null)for(String pair:q.split("&")){int eq=pair.indexOf('=');if(eq>0)out.put(URLDecoder.decode(pair.substring(0,eq),"UTF-8").toLowerCase(Locale.ROOT),URLDecoder.decode(pair.substring(eq+1),"UTF-8"));}}catch(Exception ignored){}return out;
    }
    static String link(String raw){
        String s=raw==null?"":raw.trim();try{
            // decodeURIComponent(data) is needed only for a fully encoded URL, not an already-raw signed query.
            if(!s.startsWith("http://")&&!s.startsWith("https://")&&!s.startsWith("/"))s=URLDecoder.decode(s,"UTF-8");
            if(s.startsWith("/"))s="https://mooc1.chaoxing.com"+s;
            String safe=CampusNavigation.https(s);if(!safe.isEmpty()&&CampusHttp.dataHost(URI.create(safe).getHost()))return safe;
        }catch(Exception ignored){}return "";
    }
    static List<JSONObject> courses(String html)throws Exception{
        authorizedHtml(html);ArrayList<JSONObject> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        Matcher links=Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a>").matcher(html);
        while(links.find()){
            String href=CampusData.attr(links.group(1),"href");if(!href.contains("stucoursemiddle"))continue;
            Map<String,String> p=parameters(href.startsWith("/")?"https://mooc1.chaoxing.com"+href:href);
            String id=p.getOrDefault("courseid",""),clazz=p.getOrDefault("clazzid",""),cpi=p.getOrDefault("cpi","");
            if(id.isEmpty()||clazz.isEmpty()||!seen.add(id+":"+clazz))continue;
            String inner=links.group(2),name="";Matcher title=Pattern.compile("(?is)<[^>]*class=[\"'][^\"']*course-name[^\"']*[\"'][^>]*>").matcher(inner);
            if(title.find())name=CampusData.attr(title.group(),"title");if(name.isEmpty()){Matcher span=Pattern.compile("(?is)<span\\b[^>]*>(.*?)</span>").matcher(inner);if(span.find())name=CampusData.clean(span.group(1));}
            if(name.isEmpty())name="学习通课程";
            out.add(new JSONObject().put("id",id).put("classId",clazz).put("cpi",cpi).put("title",name));
        }
        // Some versions put the same course URL in an onclick/data attribute instead of <a href>.
        Matcher inline=Pattern.compile("(?i)stucoursemiddle\\?[^\\s\"'<>]+").matcher(html);
        while(inline.find()){
            Map<String,String> p=parameters("https://mooc1.chaoxing.com/visit/"+CampusData.clean(inline.group()));
            String id=p.getOrDefault("courseid",""),clazz=p.getOrDefault("clazzid",""),cpi=p.getOrDefault("cpi","");
            if(!id.matches("[a-zA-Z0-9_-]+")||!clazz.matches("[a-zA-Z0-9_-]+")||!seen.add(id+":"+clazz))continue;
            String part=html.substring(inline.end(),Math.min(html.length(),inline.end()+2500)),name="学习通课程";
            Matcher title=Pattern.compile("(?is)<[^>]*class=[\"'][^\"']*course-name[^\"']*[\"'][^>]*>").matcher(part);
            if(title.find()){String value=CampusData.attr(title.group(),"title");if(!value.isEmpty())name=value;}
            out.add(new JSONObject().put("id",id).put("classId",clazz).put("cpi",cpi).put("title",name));
        }
        if(out.isEmpty()&&!html.matches("(?s).*(暂无课程|没有课程|还没有课程|未加入课程|暂无数据).*") )throw new IllegalStateException("学习通网页版课程列表结构未识别。");return out;
    }
    static CampusData.Batch fromListHtml(String html)throws Exception{
        return fromListHtml(html,null,System.currentTimeMillis());
    }
    static CampusData.Batch fromListHtml(String html,CampusHttp http,long readAt)throws Exception{
        authorizedHtml(html);CampusData.Batch batch=new CampusData.Batch("chaoxing");batch.partial=true;Set<String> ids=new HashSet<>();
        Matcher li=Pattern.compile("(?is)<li\\b([^>]*)>(.*?)</li>").matcher(html);
        while(li.find()){
            String raw=CampusData.attr(li.group(1),"data");if(raw.isEmpty())continue;String link=link(raw);Map<String,String> p=parameters(link);
            String course=p.getOrDefault("courseid",""),clazz=p.getOrDefault("classid",p.getOrDefault("clazzid",""));
            if(course.isEmpty()||clazz.isEmpty())continue;
            JSONObject c=new JSONObject().put("id",course).put("classId",clazz).put("title","学习通");
            JSONArray tasks=CampusData.assignments(li.group(),c,readAt);for(int i=0;i<tasks.length();i++){JSONObject item=tasks.getJSONObject(i);if(ids.add(item.getString("id")))batch.ddls.put(item);}
        }
        if(batch.ddls.length()==0&&!html.matches("(?s).*(暂无作业|没有作业|暂无数据).*"))throw new IllegalStateException("当前页面还没有可识别的作业列表，请先打开「我的作业」。");
        ChaoxingReader.enrich(batch,http);
        batch.warnings.add("仅导入当前列表，保留未显示的记录");return batch;
    }
}
