package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
public class HealthLogCheck {
    static int n;
    static void check(boolean ok){if(!ok)throw new AssertionError("failed "+(n+1));n++;}
    static final LocalDate day=LocalDate.parse("2025-04-05");
    static final long t=day.atStartOfDay(ZoneOffset.UTC).toEpochSecond();
    static JSONObject row(JSONObject value)throws Exception{return new JSONObject().put("time",t).put("value",value.toString());}
    static void put(JSONObject days,String key,JSONObject v)throws Exception{
        HealthLog.merge(days,key,new JSONArray().put(row(v)),day,day);
    }
    public static void main(String[] argv)throws Exception{
        JSONObject days=new JSONObject();
        put(days,"steps",new JSONObject().put("steps",3000).put("distance",1200).put("name","SyntheticPrivate"));
        put(days,"intensity",new JSONObject().put("duration",45));
        put(days,"stress",new JSONObject().put("avg_stress",24));
        put(days,"heart_rate",new JSONObject().put("avg_hr",80).put("avg_rhr",66));
        put(days,"valid_stand",new JSONObject().put("count",10));
        put(days,"calories",new JSONObject().put("calories",300));
        put(days,"spo2",new JSONObject().put("avg_spo2",97));
        put(days,"weight",new JSONObject().put("weight",60.5));
        put(days,"weight",new JSONObject().put("weight",61000));
        JSONObject d=days.getJSONObject(day.toString());
        check(d.getInt("steps")==3000&&d.getInt("distance")==1200);
        check(d.getInt("valid_stand")==10&&d.getInt("calories")==300&&d.getInt("intensity")==45);
        check(d.getInt("heart_rate")==80&&d.getInt("resting")==66);
        check(d.getInt("stress")==24&&d.getInt("spo2")==97&&d.getDouble("weight")==60.5);
        JSONObject run=row(new JSONObject().put("start_time",t).put("duration",1800).put("gps","SyntheticPrivate"));
        HealthLog.merge(days,"sport",new JSONArray().put(run).put(run),day,day);
        check(d.getInt("sport")==30&&d.getInt("sessions")==1);
        JSONObject meal=row(new JSONObject().put("energy_kcal",300).put("food","SyntheticPrivate")).put("sid","a");
        HealthLog.merge(days,"diet",new JSONArray().put(meal).put(meal),day,day);
        check(d.getInt("diet")==1&&d.getInt("loggedKcal")==300);
        HealthLog.merge(days,"diet",new JSONArray().put(meal).put(row(new JSONObject().put("calories",200))),day,day);
        check(!d.has("loggedKcal")&&d.getInt("diet")==2);
        put(days,"menstruation",new JSONObject().put("is_predicted",true).put("is_menstruating",true));
        check(!d.has("period"));
        put(days,"menstruation",new JSONObject().put("is_menstruating",true));
        check(d.getInt("period")==1);
        HealthLog.supplement(days,day+" 饮食 1800\n"+day+" 经期 0",day);
        check(d.getInt("period")==0&&d.getInt("intake")==1800);
        check(!days.toString().contains("SyntheticPrivate"));
        JSONObject weeks=new JSONObject();
        for(int i=0;i<28;i++){
            HealthLog.day(weeks,day.plusDays(i)).put("steps",i%2==0?7000:1000);
            HealthLog.day(weeks,day.plusDays(i+1)).put("sleep",i%2==0?420:360);
        }
        check(HealthLog.summary(weeks).contains("7小时、6小时"));
        HealthLog.day(weeks,day).put("weight",51.25).put("period",1).put("intake",1975);
        String share=HealthLog.weekly(weeks).toString();
        check(share.contains("步数")&&!share.contains("51.25")&&!share.contains("1975")&&!share.contains(day.toString())&&!share.contains("经期"));
        weeks.getJSONObject(day.toString()).remove("steps");
        check(!HealthLog.summary(weeks).contains("步数"));
        JSONObject root=new JSONObject().put("profile",new JSONObject()).put("calendarDays",new JSONArray());
        JSONObject payload=SupportData.build(root,HealthLog.steps(days,new JSONObject()),t*1000,"week",1).packet;
        check(!payload.toString().matches(".*(intake|diet|period|menstruation|weight|steps|SyntheticPrivate).*"));
        System.out.println("PASS long-term health: "+n+" checks");
    }
}
