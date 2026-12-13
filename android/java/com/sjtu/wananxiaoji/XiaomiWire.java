package com.sjtu.wananxiaoji;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.net.ssl.HttpsURLConnection;

/** Personal Mi Fitness session protocol. Adapted from mifit, MIT, see THIRD_PARTY_NOTICES. */
final class XiaomiWire {
    private static final SecureRandom RANDOM=new SecureRandom();
    static byte[] bytes(String text){return text.getBytes(StandardCharsets.UTF_8);}
    static String b64(byte[] data){return Base64.getEncoder().encodeToString(data);}
    static byte[] un64(String text){return Base64.getDecoder().decode(text);}
    static String sha1(String text)throws Exception{return b64(MessageDigest.getInstance("SHA-1").digest(bytes(text)));}
    static String encode(String text)throws Exception{return URLEncoder.encode(text,"UTF-8");}
    static String nonce(){
        byte[] random=new byte[8];RANDOM.nextBytes(random);
        return b64(ByteBuffer.allocate(12).put(random).putInt((int)(System.currentTimeMillis()/60000)).array());
    }
    static byte[] key(String security,String nonce)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");hash.update(un64(security));return hash.digest(un64(nonce));
    }
    static String signature(String path,Map<String,String> fields,String signed)throws Exception{
        StringBuilder text=new StringBuilder("GET&"+path);
        for(Map.Entry<String,String> field:new TreeMap<>(fields).entrySet())text.append('&').append(field.getKey()).append('=').append(field.getValue());
        return sha1(text.append('&').append(signed).toString());
    }

    static Map<String,String> encrypt(String path,String data,String nonce,String security)throws Exception{
        byte[] key=key(security,nonce);String signed=b64(key);
        Map<String,String> plain=new TreeMap<>();plain.put("data",data);
        plain.put("rc4_hash__",signature(path,plain,signed));
        Rc4 stream=new Rc4(key);Map<String,String> encrypted=new TreeMap<>();
        for(Map.Entry<String,String> field:plain.entrySet())encrypted.put(field.getKey(),b64(stream.apply(bytes(field.getValue()))));
        encrypted.put("signature",signature(path,encrypted,signed));encrypted.put("_nonce",nonce);return encrypted;
    }
    static String query(Map<String,String> fields)throws Exception{
        StringBuilder result=new StringBuilder();
        for(Map.Entry<String,String> field:fields.entrySet()){
            if(result.length()>0)result.append('&');
            result.append(encode(field.getKey())).append('=').append(encode(field.getValue()));
        }
        return result.toString();
    }
    static JSONObject json(String raw)throws Exception{
        String text=raw.trim();if(text.startsWith("&&&START&&&"))text=text.substring(11);
        return new JSONObject(text);
    }
    static URI accountUrl(String url)throws Exception{
        URI uri=NativeHttp.publicHttps(url);String host=uri.getHost();
        if(!"account.xiaomi.com".equals(host)&&!host.endsWith(".account.xiaomi.com"))throw new SecurityException("Unexpected account host");
        return uri;
    }
    static Reply get(URI uri,String cookie,int timeout)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(timeout);
        c.setRequestProperty("Accept","application/json");
        if("hlth.io.mi.com".equals(uri.getHost()))c.setRequestProperty("region_tag","cn");
        if(cookie!=null&&!cookie.isEmpty())c.setRequestProperty("Cookie",cookie);
        try{
            int code=c.getResponseCode();String body="";
            InputStream stream=code<400?c.getInputStream():c.getErrorStream();
            if(stream!=null)try(InputStream input=stream){body=NativeHttp.read(input,5_000_000);}
            Map<String,String> cookies=new TreeMap<>();
            for(Map.Entry<String,List<String>> header:c.getHeaderFields().entrySet()){
                if(!"Set-Cookie".equalsIgnoreCase(header.getKey()))continue;
                for(String raw:header.getValue())try{for(HttpCookie part:HttpCookie.parse(raw))cookies.put(part.getName(),part.getValue());}catch(IllegalArgumentException ignored){}
            }
            return new Reply(code,body,cookies,c.getHeaderField("Extension-Pragma"));
        }finally{c.disconnect();}
    }
    static JSONObject exchange(JSONObject payload,String device)throws Exception{
        String security=payload.optString("ssecurity"),nonce=payload.optString("nonce"),location=payload.optString("location");
        if(!nonce.matches("-?[0-9]+")||security.isEmpty()||location.isEmpty())throw new IllegalArgumentException("Incomplete login");
        URI destination=NativeHttp.publicHttps(location);
        String host=destination.getHost();
        if(!"sts-hlth.io.mi.com".equals(host)&&!host.endsWith(".sts-hlth.io.mi.com"))throw new SecurityException("Unexpected token host");
        String url=location+(location.contains("?")?"&":"?")+"clientSign="+encode(sha1("nonce="+nonce+"&"+security))+"&_userIdNeedEncrypt=true";
        Reply reply=get(new URI(url),"",15000);
        if(reply.code!=200&&reply.code!=302)throw new IllegalStateException("Token exchange failed");
        String token=reply.cookies.getOrDefault("miothealth_serviceToken",reply.cookies.getOrDefault("serviceToken",""));
        if(token.isEmpty()||payload.optString("userId").isEmpty()||payload.optString("cUserId").isEmpty())throw new IllegalStateException("No Mi Fitness session");
        return new JSONObject().put("security",security).put("token",token).put("user",payload.optString("userId"))
                .put("cuser",payload.optString("cUserId")).put("pass",payload.optString("passToken")).put("device",device);
    }
    static JSONObject accepted(Reply response,JSONObject previous)throws Exception{
        if(response.code!=200)throw new IllegalStateException("Account unavailable");
        JSONObject payload=json(response.body);
        if(payload.optInt("code",-1)!=0)throw new IllegalStateException("Login not approved");
        if(payload.optInt("securityStatus",0)!=0)throw new IllegalStateException("Additional Xiaomi confirmation required");
        if(response.pragma!=null){
            JSONObject extra=json(response.pragma);
            for(String field:new String[]{"ssecurity","nonce"})if(!payload.has(field)&&extra.has(field))payload.put(field,extra.get(field));
        }
        for(String field:new String[]{"userId","cUserId","passToken"}){
            if(!payload.has(field)&&response.cookies.containsKey(field))payload.put(field,response.cookies.get(field));
            if(!payload.has(field)&&previous!=null){
                String key=field.equals("userId")?"user":field.equals("cUserId")?"cuser":"pass";payload.put(field,previous.optString(key));
            }
        }
        return payload;
    }
    static JSONObject renew(JSONObject session)throws Exception{
        String cookie="userId="+session.getString("user")+"; passToken="+session.getString("pass")+"; deviceId="+session.getString("device");
        Reply reply=get(accountUrl("https://account.xiaomi.com/pass/serviceLogin?sid=miothealth&_json=true"),cookie,15000);
        return exchange(accepted(reply,session),session.getString("device"));
    }
    static JSONObject health(JSONObject session,JSONObject data)throws Exception{
        return health(session,data,"get_aggregated_fitness_data_by_time");
    }
    private static JSONObject health(JSONObject session,JSONObject data,String route)throws Exception{
        String path="/app/v1/data/"+route,nonce=nonce();
        Map<String,String> fields=encrypt(path,data.toString(),nonce,session.getString("security"));
        String cookie="serviceToken="+session.getString("token")+"; cUserId="+session.getString("cuser")+"; userId="+session.getString("user")+"; locale=zh_cn";
        Reply reply=get(new URI("https://hlth.io.mi.com"+path+"?"+query(fields)),cookie,15000);
        if(reply.code==401)throw new LoginExpired();
        if(reply.code!=200)throw new IllegalStateException("Health cloud unavailable");
        String plain=reply.body.trim();
        JSONObject result=plain.startsWith("{")?json(plain):json(new String(new Rc4(key(session.getString("security"),nonce)).apply(un64(plain)),StandardCharsets.UTF_8));
        int code=result.optInt("code",-1);
        if(code==2||code==401)throw new LoginExpired();
        if(code!=0)throw new IllegalStateException("Data request not accepted");
        return result.getJSONObject("result");
    }
    static JSONArray history(JSONObject session,String source,java.time.LocalDate from,java.time.LocalDate to)throws Exception{
        boolean weight=source.equals("weight")||source.equals("menstruation"),sport=source.equals("sport"),diet=source.equals("diet");
        java.time.ZoneId zone=weight||sport||diet?HealthLog.Z:java.time.ZoneOffset.UTC;
        long lo=from.atStartOfDay(zone).toEpochSecond(),hi=to.plusDays(1).atStartOfDay(zone).toEpochSecond()-1;
        if(!weight&&!sport&&!diet)hi=to.atStartOfDay(zone).toEpochSecond();
        JSONObject args=new JSONObject().put("reverse",true).put("limit",50)
            .put("start_time",lo-(sport?1:86400)).put("end_time",Math.min(hi,System.currentTimeMillis()/1000));
        if(diet)args.put("dining",0);else if(!sport)args.put("key",source);
        if(!weight&&!sport&&!diet)args.put("tag","daily_report");
        String route=diet?"get_diet_records_by_time":weight?"get_fitness_data_by_time":sport?"get_sport_records_by_time":"get_aggregated_fitness_data_by_time";
        JSONArray rows=new JSONArray();java.util.Set<String> cursors=new java.util.HashSet<>();
        for(int page=0;page<10;page++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            JSONObject result=health(session,args,route);
            JSONArray part=result.getJSONArray(diet?"diet_records":sport?"sport_records":"data_list");
            for(int i=0;i<part.length();i++)rows.put(part.get(i));
            if(!result.optBoolean("has_more")&&result.optInt("has_more")!=1)return rows;
            String cursor=result.optString("next_key","");
            if(cursor.isEmpty()||cursor.equals("null")||!cursors.add(cursor))break;
            args.put("next_key",cursor);
        }
        throw new IllegalStateException("Incomplete history");
    }
    static JSONArray sleepRows(JSONObject session)throws Exception{
        long end=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond();
        JSONObject params=new JSONObject().put("tag","daily_report").put("key","sleep").put("reverse",true).put("limit",50)
                .put("start_time",end-8*86400).put("end_time",end);
        JSONArray rows=new JSONArray();String last="";
        for(int page=0;page<5;page++){
            JSONObject result=health(session,params);
            JSONArray data=result.optJSONArray("data_list");if(data!=null)for(int i=0;i<data.length();i++)rows.put(data.get(i));
            if(!result.optBoolean("has_more"))return rows;
            String next=result.optString("next_key","");
            if(next.isEmpty()||next.equals("null")||next.equals(last))throw new IllegalStateException("Incomplete sleep page");
            last=next;params.put("next_key",next);
        }
        throw new IllegalStateException("Sleep result was incomplete");
    }
    static final class Reply{
        final int code;final String body,pragma;final Map<String,String> cookies;
        Reply(int code,String body,Map<String,String> cookies,String pragma){this.code=code;this.body=body;this.cookies=cookies;this.pragma=pragma;}
    }
    static final class LoginExpired extends Exception { private static final long serialVersionUID=1L; }
    static final class Rc4{
        final int[] state=new int[256];int i,j;
        Rc4(byte[] key){
            for(int n=0;n<256;n++)state[n]=n;
            int k=0;for(int n=0;n<256;n++){k=(k+state[n]+(key[n%key.length]&255))&255;int a=state[n];state[n]=state[k];state[k]=a;}
            apply(new byte[1024]);
        }
        byte[] apply(byte[] data){
            byte[] out=new byte[data.length];
            for(int n=0;n<data.length;n++){i=(i+1)&255;j=(j+state[i])&255;int a=state[i];state[i]=state[j];state[j]=a;out[n]=(byte)(data[n]^state[(state[i]+state[j])&255]);}
            return out;
        }
    }
}
