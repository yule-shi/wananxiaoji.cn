package com.sjtu.wananxiaoji;
import org.json.*;
import java.util.regex.*;
import java.time.*;
import java.util.*;

/** Fields and personal-order statuses observed in the official PC orders frontend. */
final class VenueData {
    static final String[] LABELS={"待支付","预订成功","已取消","申诉中","申诉成功","申诉失败","已爽约","已使用","支付超时取消","已确认待支付","爽约申诉中","爽约申诉失败","爽约申诉成功","取消订单退款中","申诉成功退款中","超时取消退款中","预订成功（差额退款中）","退款失败","已使用（差额退款中）","已签退","未签退","超时签退","系统取消退款中","系统取消"};
    static void classify(JSONObject e)throws Exception{
        String s=e.optString("sourceStatus"),label=s;
        if(s.matches("\\d+")){int n=Integer.parseInt(s);label=n>=0&&n<LABELS.length?LABELS[n]:n==99?"已过期":"状态待核对";}
        e.put("sourceStatusLabel",label);
        // Historical, cancelled, unpaid and disputed orders are not upcoming bookings.
        if(s.matches("\\d+")&&!s.equals("1")&&!s.equals("16"))e.put("status","cancelled");
        else if(!s.startsWith("预订成功")&&s.matches(".*(取消|退款|已退|关闭|作废|已签退|已使用|已过期|已爽约).*"))e.put("status","cancelled");
    }
    private static final Pattern RANGE=Pattern.compile("(?<!\\d)(\\d{1,2}:\\d{2})(?::\\d{2})?\\s*(?:[-—–~～至到]|&ndash;)+\\s*(\\d{1,2}:\\d{2})(?::\\d{2})?(?!\\d)");
    private static String value(JSONObject row,String... keys){
        if(row==null)return "";
        for(String key:keys){
            Object v=row.opt(key);
            if(!(v instanceof String || v instanceof Number))continue;
            String s=CampusData.clean(v.toString());
            if(!s.isEmpty()&&!s.equalsIgnoreCase("null")&&!s.equals("-"))return s;
        }
        return "";
    }
    private static String orderId(JSONObject row){return value(row,"pOrderid","pOrderId","orderId","id");}
    private static String name(JSONObject row){return value(row,"venuename","venueName","venName","siteName");}
    private static String state(JSONObject row){return value(row,"orderstateid","orderStateId","orderStateName","orderstateName","statusName","stateName");}
    private static String day(JSONObject row){
        String raw=value(row,"scheduleDate","scDate");
        LocalDate d=CampusData.date(raw);
        return d==null?"":d.toString();
    }
    private static String normalize(String text){return text.replace('：',':').replace('－','-');}
    private static JSONArray slots(JSONObject row){
        for(String key:new String[]{"space","spaces","spaceInfo"}){
            JSONArray a=row.optJSONArray(key);
            if(a!=null&&a.length()>0&&a.optJSONObject(0)!=null)return a;
        }
        return null;
    }
    private static JSONArray readSlots(JSONObject row)throws Exception{
        JSONArray a=slots(row);
        if(a!=null)return a;
        a=new JSONArray();
        Matcher times=RANGE.matcher(normalize(value(row,"spaceInfo")));
        while(times.find())a.put(new JSONObject().put("scheduleTime",times.group(1)+"-"+times.group(2)));
        if(a.length()==0)a.put(row);
        return a;
    }
    private static String range(JSONObject slot){
        String raw=normalize(value(slot,"scheduleTime","time","timeAppointment"));
        Matcher match=RANGE.matcher(raw);
        if(match.find())return match.group(1)+"-"+match.group(2);
        String a=value(slot,"startTime"),z=value(slot,"endTime");
        return a.isEmpty()||z.isEmpty()?"":normalize(a+"-"+z);
    }
    private static void append(CampusData.Batch b,JSONObject row,JSONObject detail)throws Exception{
        String order=orderId(row),venue=name(row),status=state(row);
        if(order.isEmpty()){b.partial=true;b.warnings.add("有预约缺少订单标识");return;}
        if(!name(detail).isEmpty())venue=name(detail);
        if(!state(detail).isEmpty())status=state(detail);
        JSONArray listed=readSlots(row),actual=detail==null?null:slots(detail);
        JSONArray spaces=actual==null?listed:actual;
        String location=value(row,"venueAddress","venueAddr","venueaddress","spaceInfo");
        if(location.isEmpty())location=value(detail,"venueaddress","venueAddress","campusName");
        for(int j=0;j<spaces.length();j++){
            JSONObject slot=spaces.optJSONObject(j);
            if(slot==null){b.partial=true;continue;}
            String d=day(slot);
            if(d.isEmpty())d=day(row);
            String time=range(slot);
            if(time.isEmpty()&&spaces.length()==1&&listed.length()==1){
                time=range(listed.optJSONObject(0));
                if(time.isEmpty()){
                    Matcher m=RANGE.matcher(normalize(value(row,"spaceInfo")));
                    if(m.find()){String candidate=m.group(1)+"-"+m.group(2);if(!m.find())time=candidate;}
                }
            }
            String field=value(slot,"subSitename","subSiteName","fieldName","spaceName");
            String title=venue.isEmpty()?name(slot):venue;
            if(!field.isEmpty()&&!title.isEmpty()&&!title.contains(field))title+=" · "+field;
            // A richer response must keep the list item's identity for merges and deletions.
            JSONObject keySlot=listed.optJSONObject(j);
            String key=order+"|"+value(keySlot,"scheduleId","subSiteId")+"|"+j;
            JSONObject e=CampusData.event("venue-"+CampusData.id(key),"venues","reservation",title,title.isEmpty()&&!field.isEmpty()?field:location);
            e.put("sourceId",order).put("sourceStatus",status).put("status","needs_confirmation");
            CampusData.setTime(e,d+" "+time);
            classify(e);
            b.events.put(e);
        }
    }
    static CampusData.Batch parse(JSONArray rows)throws Exception{return read(rows,null,LocalDate.now(CampusData.CN));}
    static CampusData.Batch read(JSONArray rows,CampusHttp client,LocalDate today)throws Exception{
        CampusData.Batch b=new CampusData.Batch("venues");
        int lookups=0,missing=0;
        Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null){b.partial=true;continue;}
            String order=orderId(row);
            if(!order.isEmpty()&&!seen.add(order))continue;
            CampusData.Batch one=new CampusData.Batch("venues");
            append(one,row,null);
            boolean need=false;
            for(int j=0;j<one.events.length();j++){
                JSONObject e=one.events.getJSONObject(j);
                if(eligible(e,today)&&(!ImportReview.exact(e)||name(row).isEmpty()))need=true;
            }
            if(client!=null&&need&&lookups<12&&!Thread.currentThread().isInterrupted()){
                lookups++;
                client.stage("正在补读场馆预约详情（"+lookups+"）");
                try{
                    JSONObject detail=client.venueDetail(order);
                    CampusData.Batch full=new CampusData.Batch("venues");
                    append(full,row,detail);
                    if(full.events.length()>0&&!full.partial){
                        // Never replace a known range with a blank one on partial responses.
                        if(full.events.length()==1&&one.events.length()==1){
                            JSONObject from=one.events.getJSONObject(0),to=full.events.getJSONObject(0);
                            if(from.optBoolean("timeConfirmed")&&!to.optBoolean("timeConfirmed")
                                &&(to.optString("date").isEmpty()||from.optString("date").equals(to.optString("date")))){
                                for(String k:new String[]{"date","startsAt","endsAt","timeText","timeConfirmed"})to.put(k,from.get(k));
                            }
                        }
                        one=full;
                    }
                }catch(Exception ignored){/* A missing detail must not drop other orders. */}
            }
            b.partial|=one.partial;b.warnings.addAll(one.warnings);
            for(int j=0;j<one.events.length();j++){
                JSONObject e=one.events.getJSONObject(j);
                if(client!=null&&eligible(e,today)&&!ImportReview.exact(e)){
                    missing++;e.put("venueIncomplete",true);
                }
                b.events.put(e);
            }
        }
        if(missing>0)b.warnings.add(missing+" 条预约资料不全，可在待办点「重新读取预约」或手动补全。");
        return b;
    }
    private static boolean eligible(JSONObject e,LocalDate today){
        LocalDate d=CampusData.date(e.optString("date"));
        return !"cancelled".equals(e.optString("status"))&&(d==null||!d.isBefore(today));
    }
}
