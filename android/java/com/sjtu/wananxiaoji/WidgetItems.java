package com.sjtu.wananxiaoji;

import java.time.*;
import java.util.*;
import org.json.*;

/** Local mutations only. A pending click must still match the displayed row. */
final class WidgetItems {
    static JSONObject add(JSONObject root,String title,Instant start,Instant end,long now)throws Exception{
        title=title.trim();
        if(title.isEmpty()||title.length()>140||start==null||end!=null&&!end.isAfter(start))throw new IllegalArgumentException();
        JSONArray rows=root.optJSONArray("ddlItems");
        if(rows==null)root.put("ddlItems",rows=new JSONArray());
        JSONObject row=new JSONObject().put("id","ddl_"+UUID.randomUUID()).put("title",title)
            .put("source","manual").put("courseOrGroup","随手记").put("dueAt",start.toString())
            .put("scheduledToday",false).put("completed",false).put("completedAt",JSONObject.NULL);
        if(end!=null)row.put("busyUntil",end.toString());
        rows.put(row);
        return root.put("updatedAt",Instant.ofEpochMilli(now).toString());
    }
    static String token(JSONObject e){
        return CampusData.id(new JSONArray().put(e.optString("id")).put(e.optString("title"))
            .put(e.optString("dueAt")).put(e.optString("endsAt",e.optString("busyUntil"))).toString());
    }
    static JSONObject mark(String raw,String token,String undoAt,long now)throws Exception{
        JSONObject root=new JSONObject(raw);
        boolean undo=!undoAt.isEmpty();
        String id="",field="";
        if(!undo){
            for(JSONObject e:ReminderPlan.agenda(raw,now))if(token.equals(token(e))){
                id=e.optString("id");field=e.optBoolean("campusEvent")?"campusEvents":"ddlItems";break;
            }
        }
        JSONObject profile=root.optJSONObject("profile");
        for(String k:new String[]{"ddlItems","campusEvents"}){
            if(!undo&&!k.equals(field))continue;
            JSONArray rows=root.optJSONArray(k);if(rows==null)continue;
            for(int i=0;i<rows.length();i++){
                JSONObject e=rows.optJSONObject(i);
                if(e==null||e.optString("id").isEmpty()||"cancelled".equals(e.optString("status"))||ImportReview.pending(e))continue;
                if(undo){
                    if(!e.optBoolean("completed")||!undoAt.equals(e.optString("completedAt"))||!token.equals(CampusData.id(e.optString("id"))))continue;
                    if(e.optBoolean("hidden")&&!e.optBoolean("widgetHidden"))continue;
                    if(e.optBoolean("widgetHidden")){e.remove("hidden");e.remove("widgetHidden");}
                }else{
                    if(!id.equals(e.optString("id"))||e.optBoolean("completed")||e.optBoolean("hidden"))continue;
                    if(profile!=null&&profile.optBoolean("ddlDeleteOnComplete"))e.put("hidden",true).put("widgetHidden",true);
                }
                e.put("completed",!undo).put("completedAt",undo?JSONObject.NULL:Instant.ofEpochMilli(now).toString());
                return root.put("updatedAt",Instant.ofEpochMilli(now).toString());
            }
        }
        return null;
    }
}
