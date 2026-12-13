package com.sjtu.wananxiaoji;
import org.json.JSONObject;
import org.json.JSONArray;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class XiaomiProtocolCheck {
    static void equal(Object a,Object b){if(!a.equals(b))throw new AssertionError("Unexpected protocol result");}
    public static void main(String[] args)throws Exception{
        String security="AAECAwQFBgcICQoLDA0ODw==",nonce="EBESExQVFhcYGRob";
        Map<String,String> values=XiaomiWire.encrypt("/app/v1/data/get_fitness_data_by_time",
                "{\"key\":\"heart_rate\",\"start_time\":1,\"end_time\":2}",nonce,security);
        equal(values.get("data"),"JNbpDfhqoS9Q8TRB73kM6RC6LmQwlBRTP/x+foM9crV+W+RaET9RAo0FHKJtKHo0");
        equal(values.get("rc4_hash__"),"xbc6kZEzkKLoaJ6cbsaNn1xsSD4gjh+5Kzd5Bg==");
        equal(values.get("signature"),"kXIza1GUipdZ4CCRF2ZrEWeDREc=");
        equal(XiaomiWire.b64(XiaomiWire.key(security,nonce)),"3Cf46O4tCKK8y7Lb1sjgf/uhlBAfw0WMNN7VX3LAlxo=");
        JSONObject fixture=new JSONObject(Files.readString(Path.of(args[0])));
        Map<String,JSONObject> rows=XiaomiSleep.normalize(fixture.getJSONObject("result").getJSONArray("data_list"));
        equal(rows.size(),1);
        JSONObject record=rows.values().iterator().next();
        equal(record.getInt("minutes"),380);
        equal(record.getInt("xiaomiDeepMinutes"),100);equal(record.getInt("xiaomiAwakeCount"),2);
        String day=rows.keySet().iterator().next();
        JSONObject previous=new JSONObject().put("date",day).put("actionLabel","我的真实小动作").put("actionCompleted",true).put("sleepQuality","good");
        JSONObject original=new JSONObject().put("profile",new JSONObject().put("targetBedtime","23:30"))
                .put("calendarDays",new JSONArray().put(previous)).put("ddlItems",new JSONArray()).put("latestWakeEvent",new JSONObject().put("date","2000-01-01"));
        JSONObject merged=new JSONObject(XiaomiSleep.merge(original.toString(),rows));
        equal(merged.getJSONArray("calendarDays").length(),1);
        equal(merged.getJSONArray("calendarDays").getJSONObject(0).getString("actionLabel"),"我的真实小动作");
        equal(merged.getJSONArray("calendarDays").getJSONObject(0).getBoolean("actionCompleted"),true);
        equal(merged.getJSONArray("calendarDays").getJSONObject(0).getString("sleepQuality"),"good");
        equal(merged.getJSONObject("latestWakeEvent").getString("sourceDeviceLabel"),"小米运动健康");
        System.out.println("PASS Java protocol against independent crypto vectors, sleep units, nap exclusion, duplicates and preserved personal feedback");
        if(args.length>1){
            XiaomiWire.Reply challenge=XiaomiWire.get(XiaomiWire.accountUrl("https://account.xiaomi.com/longPolling/loginUrl?sid=miothealth&_json=true"),"",15000);
            JSONObject data=XiaomiWire.json(challenge.body);
            equal(challenge.code,200);equal(data.getInt("code"),0);
            XiaomiWire.accountUrl(data.getString("loginUrl"));XiaomiWire.accountUrl(data.getString("lp"));
            System.out.println("PASS native Java transport to Xiaomi official QR entry; no account login performed");
        }
    }
}
