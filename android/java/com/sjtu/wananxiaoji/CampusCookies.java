package com.sjtu.wananxiaoji;
import org.json.*;
import java.net.*;
import java.util.*;

/** Per-host/path browser seed plus normal Set-Cookie processing; no global CookieHandler. */
final class CampusCookies {
    static final String[] PATHS={"/","/base","/app/","/visit/","/visit/stucoursemiddle","/mooc2/","/mooc2/work/","/mooc-ans/","/mooc-ans/mooc2/work/","/mooc2-ans/","/mooc2-ans/visit/","/mycourse/","/work/","/apis/login/"};
    static String[] paths(String host){
        return host.equals("sports.sjtu.edu.cn")?new String[]{"/","/venue/","/venue/personal/"}:PATHS;
    }
    private final JSONObject seed;
    private final CookieManager updated=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);
    private final List<HttpCookie> replaced=new ArrayList<>();
    CampusCookies(JSONObject seed){this.seed=seed;}
    String header(URI uri)throws Exception{
        String host=uri.getHost(),path=uri.getPath(),base=seed.optString(host,"");JSONObject all=seed.optJSONObject("_pathCookies"),scopes=all==null?null:all.optJSONObject(host);int longest=0;
        if(scopes!=null){Iterator<String> keys=scopes.keys();while(keys.hasNext()){String p=keys.next();if(path.startsWith(p)&&p.length()>longest){base=scopes.optString(p);longest=p.length();}}}
        LinkedHashMap<String,String> values=new LinkedHashMap<>();add(values,base);
        for(HttpCookie cookie:replaced)if(matches(cookie,uri))values.remove(cookie.getName());
        Map<String,List<String>> dynamic=updated.get(uri,Collections.emptyMap());
        for(Map.Entry<String,List<String>> e:dynamic.entrySet())if(e.getKey().equalsIgnoreCase("Cookie"))for(String value:e.getValue())add(values,value);
        return String.join("; ",values.values());
    }
    private void add(Map<String,String> values,String raw)throws Exception{
        if(raw.contains("\r")||raw.contains("\n"))throw new IllegalStateException("会话格式不可用。");
        for(String pair:raw.split(";")){pair=pair.trim();int eq=pair.indexOf('=');if(eq>0&&!pair.startsWith("$"))values.put(pair.substring(0,eq),pair);}
    }
    private boolean matches(HttpCookie cookie,URI uri){String domain=cookie.getDomain(),path=cookie.getPath(),host=uri.getHost();if(domain==null||path==null)return false;domain=domain.replaceFirst("^\\.","");String actual=uri.getPath();return (host.equals(domain)||host.endsWith("."+domain))&&(actual.equals(path)||actual.startsWith(path.endsWith("/")?path:path+"/"));}
    void receive(URI uri,Map<String,List<String>> headers)throws Exception{
        if(headers==null)return;updated.put(uri,headers);
        for(Map.Entry<String,List<String>> e:headers.entrySet())if(e.getKey()!=null&&e.getKey().equalsIgnoreCase("Set-Cookie"))for(String value:e.getValue())try{for(HttpCookie c:HttpCookie.parse(value)){
            if(c.getDomain()==null)c.setDomain(uri.getHost());if(c.getPath()==null){String p=uri.getPath();c.setPath(p.contains("/")?p.substring(0,p.lastIndexOf('/')+1):"/");}
            String domain=c.getDomain().replaceFirst("^\\.","");if(uri.getHost().equals(domain)||uri.getHost().endsWith("."+domain))replaced.add(c);
        }}catch(IllegalArgumentException ignored){}
    }
    JSONObject snapshot()throws Exception{
        JSONObject out=new JSONObject(seed.toString()),paths=new JSONObject();
        for(String host:CampusHttp.HOSTS){JSONObject scoped=new JSONObject();for(String path:paths(host))scoped.put(path,header(URI.create("https://"+host+path)));paths.put(host,scoped);out.put(host,scoped.optString("/"));}
        return out.put("_pathCookies",paths);
    }
}
