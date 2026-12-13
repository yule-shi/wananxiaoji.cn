package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
import java.util.*;

/** Owner review of imported content and exact times, bound to the actual source snapshot. */
final class ImportReview {
    static boolean imported(JSONObject e){return !EarlyClasses.course(e)&&("exams".equals(e.optString("origin"))||"venues".equals(e.optString("origin"))||"exam".equals(e.optString("kind"))||"reservation".equals(e.optString("kind"))||"chaoxing".equals(e.optString("source"))||"chaoxing".equals(e.optString("campusOrigin")));}
    static boolean ranged(JSONObject e){return "exam".equals(e.optString("kind"))||"reservation".equals(e.optString("kind"));}
    static boolean title(String value){return !value.trim().isEmpty()&&value.length()<=200&&!value.matches("[\\d\\s:年月日./-]+")&&!Arrays.asList("作业","考试","预约","场馆预约","名称未读取").contains(value.trim());}
    static boolean exact(JSONObject e){try{
        if(!title(e.optString("title")))return false;
        Instant a=Instant.parse(e.optString(ranged(e)?"startsAt":"dueAt"));
        return !ranged(e)||Instant.parse(e.optString("endsAt")).isAfter(a);
    }catch(Exception ignored){return false;}}
    static boolean pending(JSONObject e){return imported(e)&&(!exact(e)||e.optString("reviewedAt").isEmpty()||!e.optString("reviewSource").equals(e.optString("reviewedSource")));}
    static JSONObject values(JSONObject e)throws Exception{
        JSONObject v=new JSONObject();for(String k:new String[]{"title","location","date","dueAt","startsAt","endsAt","sourceStatus"})v.put(k,e.optString(k));
        if(e.has("partialDeadline"))v.put("partialDeadline",e.optString("partialDeadline"));
        if(e.has("estimatedDueAt"))v.put("estimatedDueAt",e.optString("estimatedDueAt"));
        return v;
    }
    static String version(JSONObject v){JSONArray fields=new JSONArray().put(v.optString("title")).put(v.optString("location")).put(v.optString("date")).put(v.optString("dueAt")).put(v.optString("startsAt")).put(v.optString("endsAt")).put(v.optString("sourceStatus"));
        if(v.has("partialDeadline"))fields.put("md:"+v.optString("partialDeadline"));
        if(v.has("estimatedDueAt"))fields.put(v.optString("estimatedDueAt"));
        return CampusData.id(fields.toString());
    }
    private static boolean close(String a,String b){
        try{return Math.abs(Instant.parse(a).toEpochMilli()-Instant.parse(b).toEpochMilli())<=120000;}
        catch(Exception invalid){return false;}
    }
    static void prepare(JSONObject e,JSONObject previous,long now)throws Exception{
        if(!imported(e))return;
        if(previous!=null&&"chaoxing".equals(e.optString("source"))&&!e.optBoolean("completed")
                &&e.optString("dueAt").isEmpty()&&!e.has("estimatedDueAt")&&!e.has("partialDeadline")){
            JSONObject old=previous.optJSONObject("sourceValues");
            if(old!=null&&!old.optString("dueAt").isEmpty())e.put("dueAt",old.optString("dueAt"));
            else if(old!=null&&old.has("partialDeadline"))e.put("partialDeadline",old.optString("partialDeadline"));
        }
        if(previous!=null&&e.has("partialDeadline")&&previous.optJSONObject("sourceValues")!=null){
            String old=previous.optJSONObject("sourceValues").optString("dueAt");
            try{
                if(Instant.parse(old).atZone(CampusData.CN).format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm",Locale.ROOT)).equals(e.optString("partialDeadline"))){
                    e.put("dueAt",old);e.remove("partialDeadline");e.remove("deadlineNote");
                }
            }catch(Exception ignored){}
        }
        // A partial refresh must not erase the owner's work when a timer disappears.
        if(previous!=null&&"chaoxing".equals(e.optString("source"))&&!e.optBoolean("completed")
                &&e.optString("dueAt").isEmpty()&&!e.has("partialDeadline")&&!e.has("estimatedDueAt")&&previous.has("estimatedDueAt")){
            e.put("estimatedDueAt",previous.optString("estimatedDueAt")).put("estimateReadAt",previous.optString("estimateReadAt"));
        }
        // Ignore minute rounding, but require fresh review for a moved deadline.
        if(previous!=null&&e.has("estimatedDueAt")){
            JSONObject old=previous.optJSONObject("sourceValues");
            String estimate=e.optString("estimatedDueAt");
            if(old!=null&&close(old.optString("estimatedDueAt"),estimate)){
                e.put("estimatedDueAt",old.optString("estimatedDueAt"));
            }else if(old!=null&&close(old.optString("dueAt"),estimate)){
                e.remove("estimatedDueAt");e.remove("estimateReadAt");e.put("dueAt",old.optString("dueAt"));
            }
        }
        JSONObject raw=values(e);String key=version(raw);
        e.put("reviewRequired",true).put("reviewSource",key).put("sourceValues",raw).put("sourceReadAt",Instant.ofEpochMilli(now).toString());e.remove("userMuted");
        if(previous!=null&&key.equals(previous.optString("reviewedSource"))&&!previous.optString("reviewedAt").isEmpty()){
            JSONObject edits=previous.optJSONObject("reviewEdits");if(edits!=null){for(String field:new String[]{"title","location","dueAt","startsAt","endsAt","date"})if(edits.has(field))e.put(field,edits.get(field));}
            e.put("reviewedAt",previous.optString("reviewedAt")).put("reviewedSource",key);if(edits!=null)e.put("reviewEdits",edits);
            if(exact(e)&&!"cancelled".equals(e.optString("status")))e.put("userConfirmed",true).put("status","active").put("timeConfirmed",true);
        }else{e.remove("reviewedAt");e.remove("reviewedSource");e.remove("reviewEdits");e.remove("userConfirmed");}
    }
    static boolean normalize(JSONObject root)throws Exception{
        String before=root.toString();
        for(String field:new String[]{"campusEvents","ddlItems"}){
            JSONArray list=root.optJSONArray(field);if(list==null)continue;JSONArray keep=new JSONArray();
            for(int i=0;i<list.length();i++){
                JSONObject e=list.getJSONObject(i);
                if(field.equals("ddlItems")&&EarlyClasses.course(e))continue;
                if("exams".equals(e.optString("origin")))e.put("kind","exam");
                if("venues".equals(e.optString("origin")))e.put("kind","reservation");
                if("venues".equals(e.optString("origin")))VenueData.classify(e);
                if(imported(e)){
                    e.put("reviewRequired",true);e.remove("userMuted");
                    if(!e.has("reviewSource")){JSONObject v=values(e);e.put("sourceValues",v).put("reviewSource",version(v));}
                }keep.put(e);
            }root.put(field,keep);
        }return !before.equals(root.toString());
    }
    static JSONObject confirm(JSONObject current,String id,JSONObject edits,long now)throws Exception{
        JSONObject root=new JSONObject(current.toString());normalize(root);JSONObject found=null;
        for(String field:new String[]{"campusEvents","ddlItems"}){JSONArray list=root.optJSONArray(field);if(list!=null)for(int i=0;i<list.length();i++){JSONObject e=list.getJSONObject(i);if(id.equals(e.optString("id"))){found=e;break;}}}
        if(found==null||!imported(found)||found.optBoolean("hidden")||"cancelled".equals(found.optString("status")))throw new IllegalStateException("这条记录已变更，请重新读取来源。");
        if(!edits.optString("reviewSource").equals(found.optString("reviewSource")))throw new IllegalStateException("来源刚有更新，请重新核对。");
        String name=CampusData.clean(edits.optString("title"));if(!title(name))throw new IllegalStateException("请填写具体的事项名称。");
        JSONObject patch=new JSONObject().put("title",name).put("location",CampusData.clean(edits.optString("location")));
        if(ranged(found)){
            Instant a=Instant.parse(edits.getString("startsAt")),z=Instant.parse(edits.getString("endsAt"));if(!z.isAfter(a))throw new IllegalStateException("结束时间需要晚于开始时间。");
            patch.put("startsAt",a.toString()).put("endsAt",z.toString()).put("date",a.atZone(CampusData.CN).toLocalDate().toString());
            found.put("timeConfirmed",true).put("userConfirmed",true).put("status","active");
        }else patch.put("dueAt",Instant.parse(edits.getString("dueAt")).toString());
        Iterator<String> keys=patch.keys();while(keys.hasNext()){String key=keys.next();found.put(key,patch.get(key));}
        found.put("reviewEdits",patch).put("reviewedAt",Instant.ofEpochMilli(now).toString()).put("reviewedSource",found.getString("reviewSource"));
        return root.put("updatedAt",Instant.ofEpochMilli(now).toString());
    }
}
