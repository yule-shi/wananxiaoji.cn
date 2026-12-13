package com.sjtu.wananxiaoji;

import java.time.*;
import java.util.*;
import org.json.*;

/** Minimized daily measurements. Dates are Shanghai days, nights use the wake day. */
final class HealthLog {
    static final String[] SOURCES={"sleep","steps","intensity","calories","valid_stand","sport","heart_rate","stress","spo2","weight","diet","menstruation"};
    static final String[] LABELS={"睡眠历史","步数与步行距离","活动分钟","活动消耗","活动次数","运动记录","心率与静息心率","压力","血氧","体重","饮食记录","女性健康 · 经期"};
    static final ZoneId Z=ZoneId.of("Asia/Shanghai");
    static JSONObject day(JSONObject days,LocalDate date)throws Exception{
        String k=date.toString();if(!days.has(k))days.put(k,new JSONObject());return days.getJSONObject(k);
    }
    static long seconds(long t){return t>100000000000L?t/1000:t;}
    static void number(JSONObject out,String k,double n,double min,double max)throws Exception{
        if(Double.isFinite(n)&&n>=min&&n<=max)out.put(k,n);
    }
    static int merge(JSONObject days,String key,JSONArray rows,LocalDate from,LocalDate to)throws Exception{
        int count=0;
        if(key.equals("sleep")){
            for(Map.Entry<String,JSONObject> entry:XiaomiSleep.normalize(rows).entrySet()){
                LocalDate d=LocalDate.parse(entry.getKey());
                if(d.isBefore(from)||d.isAfter(to))continue;
                JSONObject e=entry.getValue(),o=day(days,d);
                o.put("sleep",e.getInt("minutes")).put("bed",e.getString("bedtime")).put("wake",e.getString("wakeTime"));
                if(e.has("xiaomiDeepMinutes"))o.put("deep",e.getInt("xiaomiDeepMinutes"));
                if(e.has("xiaomiAwakeCount"))o.put("awake",e.getInt("xiaomiAwakeCount"));
                count++;
            }
            return count;
        }
        TreeMap<LocalDate,JSONObject> parsed=new TreeMap<>();
        Set<String> meals=new HashSet<>();
        Set<Long> sessions=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null||row.optBoolean("deleted")||row.optInt("deleted")==1)continue;
            try{
                JSONObject v=row.optJSONObject("value");
                if(v==null)try{v=new JSONObject(row.getString("value"));}catch(Exception badValue){
                    if(!key.equals("diet")&&!key.equals("menstruation"))continue;
                    v=new JSONObject();
                }
                long t=seconds(key.equals("sport")?v.optLong("start_time"):row.optLong("time"));
                LocalDate d=Instant.ofEpochSecond(t).atZone(Z).toLocalDate();
                if(d.isBefore(from)||d.isAfter(to)||t>System.currentTimeMillis()/1000+300)continue;
                JSONObject out=parsed.computeIfAbsent(d,x->new JSONObject());
                switch(key){
                    case "diet":
                        String id=row.optString("sid","");
                        if(id.isEmpty())id=t+"-"+row.optString("dining")+"-"+row.optString("value").hashCode();
                        if(!meals.add(id))continue;
                        out.put("diet",out.optInt("diet")+1);
                        double kcal=v.optDouble("energy_kcal",v.optDouble("kcal",v.optDouble("calories_kcal")));
                        if(kcal>0&&kcal<15000)out.put("loggedKcal",out.optDouble("loggedKcal",0)+kcal);
                        else out.put("incompleteDiet",true);
                        break;
                    case "menstruation":
                        out.put("menstruation",true);
                        // No inference from dates, forecasts, symptoms or an absent value.
                        if(v.optBoolean("predicted")||v.optBoolean("is_predicted")||v.optInt("predicted")==1||v.optInt("is_predicted")==1||
                           v.optBoolean("forecast")||v.optBoolean("prediction")||v.optBoolean("estimated"))break;
                        Object flag=v.opt("is_menstruating");
                        if(flag instanceof Boolean)out.put("period",((Boolean)flag)?1:0);
                        break;
                    case "steps":number(out,key,v.optDouble("steps"),0,200000);number(out,"distance",v.optDouble("distance"),0,300000);break;
                    case "intensity":number(out,key,v.optDouble("duration"),0,1440);break;
                    case "calories":number(out,key,v.optDouble("calories"),0,15000);break;
                    case "valid_stand":number(out,key,v.optDouble("count"),0,1440);break;
                    case "heart_rate":number(out,key,v.optDouble("avg_hr"),1,300);number(out,"resting",v.optDouble("avg_rhr"),1,300);break;
                    case "spo2":number(out,key,v.optDouble("avg_spo2"),1,100);break;
                    case "stress":number(out,key,v.optDouble("avg_stress"),0,100);break;
                    case "weight":
                        double kg=v.optDouble("weight");
                        if(kg>=10&&kg<=500&&t>out.optLong("weightTime"))out.put("weight",kg).put("weightTime",t);
                        break;
                    case "sport":
                        int sec=v.optInt("duration");if(sec<=0||sec>86400||!sessions.add(t))continue;
                        out.put("sportSeconds",out.optInt("sportSeconds")+sec).put("sport",Math.round(out.getInt("sportSeconds")/60.0));
                        out.put("sessions",out.optInt("sessions")+1);
                        break;
                    default:continue;
                }
            }catch(Exception ignored){}
        }
        for(Map.Entry<LocalDate,JSONObject> e:parsed.entrySet()){
            JSONObject fields=e.getValue();if(fields.length()==0)continue;
            JSONObject record=day(days,e.getKey());
            if(key.equals("diet")){
                record.remove("loggedKcal");record.remove("incompleteDiet");
                if(fields.optBoolean("incompleteDiet"))fields.remove("loggedKcal");
            }
            if(key.equals("menstruation")&&!record.optBoolean("manualPeriod"))record.remove("period");
            for(Iterator<String> it=fields.keys();it.hasNext();){String n=it.next();if(!n.equals("period")||!record.optBoolean("manualPeriod"))record.put(n,fields.get(n));}
            count++;
        }
        return count;
    }
    static int count(JSONObject days,String field){
        int n=0;for(Iterator<String> i=days.keys();i.hasNext();){JSONObject o=days.optJSONObject(i.next());if(o!=null&&o.has(field))n++;}return n;
    }
    static JSONObject steps(JSONObject days,JSONObject fallback)throws Exception{
        for(Iterator<String> it=days.keys();it.hasNext();){
            String d=it.next();JSONObject row=days.optJSONObject(d);if(row!=null&&row.has("steps")&&!fallback.has(d))fallback.put(d,row.getInt("steps"));
        }
        return fallback;
    }
    // Include only actual paired observations. A missing record is never a zero.
    static String compare(JSONObject days,String key,String label,double gap){
        ArrayList<double[]> pairs=new ArrayList<>();
        for(Iterator<String> it=days.keys();it.hasNext();){
            String date=it.next();JSONObject day=days.optJSONObject(date);
            if(day==null||!day.has(key))continue;
            JSONObject next=days.optJSONObject(LocalDate.parse(date).plusDays(1).toString());
            if(next==null||next.optInt("sleep")<90)continue;
            pairs.add(new double[]{day.optDouble(key),next.optInt("sleep")});
        }
        if(pairs.size()<28)return "";
        pairs.sort(Comparator.comparingDouble(a->a[0]));
        int size=pairs.size(),k=size/3;
        if(pairs.get(size-k)[0]-pairs.get(k-1)[0]<gap)return "";
        int lo=0,hi=0;
        for(int i=0;i<k;i++){lo+=pairs.get(i)[1];hi+=pairs.get(size-i-1)[1];}
        return label+"较多和较少的各 "+k+" 天，当晚平均睡眠分别为 "+SupportData.duration(hi/k)+"、"+SupportData.duration(lo/k)+"。";
    }
    // Only anonymous aggregate comparisons. No dates, measurements, weight or cycle fields.
    static JSONArray weekly(JSONObject days){
        JSONArray rows=new JSONArray();
        for(String[] m:new String[][]{{"steps","步数","1000"},{"intensity","活动分钟","10"},{"sport","运动分钟","10"},{"valid_stand","活动次数","2"}}){
            String line=compare(days,m[0],m[1],Double.parseDouble(m[2]));
            if(!line.isEmpty())rows.put(line);
        }
        return rows;
    }
    static String summary(JSONObject days){
        StringBuilder b=new StringBuilder();
        for(String[] m:new String[][]{{"steps","步数","1000"},{"intensity","活动分钟","10"},{"sport","运动分钟","10"},{"valid_stand","活动次数","2"},{"stress","压力记录值","5"},{"heart_rate","心率记录值","5"},{"resting","静息心率记录值","4"},{"spo2","血氧记录值","2"},{"calories","活动消耗","100"},{"loggedKcal","饮食条目记录热量","150"},{"intake","补记的全天热量","150"},{"period","经期标记","1"}}){
            String line=compare(days,m[0],m[1],Double.parseDouble(m[2]));
            if(m[0].equals("period"))line=line.replace("经期标记较多和较少","明确标记经期和非经期");
            if(!line.isEmpty())b.append(line).append("\n\n");
        }
        TreeSet<String> weights=new TreeSet<>();
        for(Iterator<String> it=days.keys();it.hasNext();){String d=it.next();if(days.optJSONObject(d)!=null&&days.optJSONObject(d).has("weight"))weights.add(d);}
        if(weights.size()>=14){
            List<String> dates=new ArrayList<>(weights);
            double first=0,last=0;for(int i=0;i<7;i++){first+=days.optJSONObject(dates.get(i)).optDouble("weight");last+=days.optJSONObject(dates.get(dates.size()-1-i)).optDouble("weight");}
            b.append(String.format(Locale.CHINA,"体重共 %d 天记录，最早与最近各 7 个记录日均值为 %.1f 和 %.1f 千克。\n\n",weights.size(),first/7,last/7));
        }
        int nights=0,minutes=0;
        for(Iterator<String> i=days.keys();i.hasNext();){
            JSONObject d=days.optJSONObject(i.next());
            if(d!=null&&d.optInt("sleep")>=90){minutes+=d.optInt("sleep");nights++;}
        }
        if(nights>0)b.insert(0,"已记录 "+nights+" 晚，平均睡眠 "+SupportData.duration(minutes/nights)+"。"+(nights<28?"先继续记录。":"")+"\n\n");
        return b.length()==0?"记录还在积累。":b.toString().trim();
    }
    static int supplement(JSONObject days,String raw,LocalDate today)throws Exception{
        int n=0;
        for(String line:raw.split("\\r?\\n")){
            if(line.trim().isEmpty())continue;
            String[] parts=line.trim().split("[,，\\s]+");
            if(parts.length!=3)throw new IllegalArgumentException();
            LocalDate date=LocalDate.parse(parts[0]);
            if(date.isAfter(today)||date.getYear()<2010)throw new IllegalArgumentException();
            double num=Double.parseDouble(parts[2]);
            if(!Double.isFinite(num))throw new IllegalArgumentException();
            String key;
            if(parts[1].equals("饮食")&&num>0&&num<30000)key="intake";
            else if(parts[1].equals("经期")&&(num==0||num==1))key="period";
            else if(parts[1].equals("体重")&&num>=10&&num<=500)key="weight";
            else if(parts[1].equals("运动")&&num>=0&&num<=1440)key="sport";
            else if(parts[1].equals("步数")&&num>=0&&num<=200000)key="steps";
            else throw new IllegalArgumentException();
            day(days,date).put(key,num);
            if(key.equals("period"))day(days,date).put("manualPeriod",true);
            n++;
        }
        if(n==0)throw new IllegalArgumentException();return n;
    }
}
