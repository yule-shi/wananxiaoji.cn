package com.sjtu.wananxiaoji;

import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;

/** Fixed-purpose read transport. Cookies are selected per host, never exposed to the app page. */
final class CampusHttp {
    static final String[] HOSTS={"j.sjtu.edu.cn","i.sjtu.edu.cn","sports.sjtu.edu.cn","passport2.chaoxing.com","sso.chaoxing.com","i.chaoxing.com","mooc1-api.chaoxing.com","mooc1.chaoxing.com","mooc2-ans.chaoxing.com"};
    private final JSONObject cookies;
    private final CampusCookies jar;
    interface Progress {void stage(String text);}
    private final Progress progress;
    CampusHttp(JSONObject cookies){this(cookies,null);}
    CampusHttp(JSONObject cookies,Progress progress){this.cookies=cookies;this.progress=progress;this.jar=new CampusCookies(cookies);}
    void stage(String message){if(progress!=null)progress.stage(message);}
    JSONObject session()throws Exception{return jar.snapshot();}
    static boolean dataHost(String host){return Arrays.asList(HOSTS).contains(host);}
    static boolean loginUrl(String raw){
        try{URI u=URI.create(raw);String h=u.getHost();return "https".equals(u.getScheme())&&u.getUserInfo()==null&&h!=null&&(h.equals("sjtu.edu.cn")||h.endsWith(".sjtu.edu.cn")||h.equals("chaoxing.com")||h.endsWith(".chaoxing.com"));}catch(Exception e){return false;}
    }
    String get(String url)throws Exception{return request(url,null);}
    String post(String url,Map<String,String> fields)throws Exception{return request(url,fields);}
    static Map<String,String> fields(String... args){Map<String,String> m=new LinkedHashMap<>();for(int i=0;i<args.length;i+=2)m.put(args[i],args[i+1]);return m;}
    static String query(Map<String,String> fields)throws Exception{StringBuilder s=new StringBuilder();for(Map.Entry<String,String> e:fields.entrySet()){if(s.length()>0)s.append('&');s.append(URLEncoder.encode(e.getKey(),"UTF-8")).append('=').append(URLEncoder.encode(e.getValue(),"UTF-8"));}return s.toString();}
    String workDetail(String url)throws Exception{return request(url,null,true);}
    private String request(String address,Map<String,String> form)throws Exception{return request(address,form,false);}
    private String request(String address,Map<String,String> form,boolean detail)throws Exception{
        String url=address;
        for(int redirect=0;redirect<6;redirect++){
            if(detail&&!ChaoxingReader.detailUrl(url))throw new IOException("详情地址已变更。");
            URI uri=URI.create(url);String host=uri.getHost();
            if(!"https".equals(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1&&uri.getPort()!=443||!dataHost(host))throw new IOException("来源跳转到未允许的地址，已停止读取。");
            HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(detail?4000:18000);c.setReadTimeout(detail?5000:18000);
            c.setRequestProperty("User-Agent",cookies.optString("_userAgent","Mozilla/5.0 (Linux; Android 17) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"));
            c.setRequestProperty("Accept","application/json,text/html;q=0.9,*/*;q=0.8");if(host.equals("i.sjtu.edu.cn")||uri.getPath().equals("/mooc2/work/list"))c.setRequestProperty("X-Requested-With","XMLHttpRequest");c.setRequestProperty("Referer","https://"+host+"/");
            String cookie=jar.header(uri);if(cookie.contains("\r")||cookie.contains("\n"))throw new IOException("会话格式不可用。");
            if(!cookie.isEmpty())c.setRequestProperty("Cookie",cookie);
            if(form!=null){byte[] data=query(form).getBytes(StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");c.setFixedLengthStreamingMode(data.length);try(OutputStream out=c.getOutputStream()){out.write(data);}}
            try{
                int code=c.getResponseCode();jar.receive(uri,c.getHeaderFields());
                if(code>=300&&code<400){String location=c.getHeaderField("Location");if(location==null)throw new IOException("来源返回不完整跳转。");String next=uri.resolve(location).toString();String upgraded=CampusNavigation.https(next);if(!upgraded.isEmpty())next=upgraded;
                    if(next.contains("antispider"))throw new IOException("学习通要求人工验证，请在官方页面完成后重试。");
                    if(next.contains("jaccount")||!host.endsWith(".chaoxing.com")&&next.matches(".*[/]login(?:[/?].*)?"))throw new IOException("登录尚未完成或已经失效，请在官方页面重新登录。");
                    url=next;form=null;continue;}
                if(code==401||code==403)throw new IOException("登录未验证，请打开官方页面重新登录。");
                if(code<200||code>=300)throw new IOException("来源暂时返回 "+code+"，原有数据已保留。");
                ByteArrayOutputStream body=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] block=new byte[8192];int n;while((n=in.read(block))!=-1){if(body.size()+n>4_000_000)throw new IOException("来源数据过大，本次未覆盖记录。");body.write(block,0,n);}}
                return new String(body.toByteArray(),StandardCharsets.UTF_8);
            }finally{c.disconnect();}
        }
        throw new IOException("来源跳转过多，请重新登录。");
    }
    CampusData.Batch read(String source,JSONObject term)throws Exception{
        if((source.equals("courses")||source.equals("exams"))&&cookies.optString("_academicRoute").equals("study"))return StudyAtSjtu.read(this,source,term);
        String year=String.valueOf(term.optInt("year")),semester=term.optString("semester");
        if(source.equals("courses"))return CampusData.courses(CampusData.object(post("https://i.sjtu.edu.cn/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151",fields("xnm",year,"xqm",semester,"kzlx","ck","xsdm",""))),term);
        if(source.equals("exams")){
            JSONArray all=new JSONArray();boolean partial=false;
            for(int page=1;page<=10;page++){
                JSONObject o=CampusData.object(post("https://i.sjtu.edu.cn/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105",fields("xnm",year,"xqm",semester,"_search","false","queryModel.showCount","100","queryModel.currentPage",String.valueOf(page),"queryModel.sortName","","queryModel.sortOrder","asc","time","5")));
                JSONArray rows=o.optJSONArray("items");if(rows==null)throw new IOException("考试结构有变化，请重新登录后重试。");
                for(int i=0;i<rows.length();i++)all.put(rows.getJSONObject(i));
                int pages=o.optInt("totalPage",0);if(rows.length()<100||pages>0&&page>=pages)break;if(page==10)partial=true;
            }
            CampusData.Batch b=CampusData.exams(all,term);b.partial|=partial;return b;
        }
        if(source.equals("venues")){
            JSONArray all=new JSONArray();boolean partial=false;
            for(int page=1;page<=10;page++){
                JSONObject o=CampusData.object(get("https://sports.sjtu.edu.cn/venue/personal/personalOrderlist?pageNo="+page+"&pageSize=50"));
                JSONArray rows=o.optJSONArray("records");if(rows==null)throw new IOException("预约结构有变化，请在场馆平台完成登录。");
                for(int i=0;i<rows.length();i++)all.put(rows.getJSONObject(i));
                if(rows.length()<50||o.optInt("pages",0)>0&&page>=o.optInt("pages"))break;if(page==10)partial=true;
            }
            CampusData.Batch b=VenueData.read(all,this,java.time.LocalDate.now(CampusData.CN));b.partial|=partial;return b;
        }
        if(source.equals("chaoxing"))return learning();
        throw new IOException("未知校园来源。");
    }
    // Only called for an order returned by this user's personal list.
    JSONObject venueDetail(String order)throws Exception{
        String url="https://sports.sjtu.edu.cn/venue/personal/personalOrderDetail?"+query(fields("orderId",order));
        JSONObject result=CampusData.object(get(url)),detail=result.optJSONObject("data");
        if(detail==null||!order.equals(CampusData.text(detail,"pOrderid","pOrderId","orderId")))
            throw new IOException("未取得对应订单详情。");
        return detail;
    }
    private CampusData.Batch learning()throws Exception{return ChaoxingReader.read(this);}
}
