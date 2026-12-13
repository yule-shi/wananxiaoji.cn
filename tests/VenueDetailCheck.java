package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
import java.util.*;
import java.net.*;
public class VenueDetailCheck {
    static int checks;
    static void check(boolean b,String note){checks++;if(!b)throw new AssertionError(note);}
    static JSONObject order(String id,int status)throws Exception{
        return new JSONObject().put("pOrderid",id).put("scDate","2031-01-04").put("orderstateid",status);
    }
    static class Client extends URLStreamHandler {
        final Map<String,JSONObject> responses=new HashMap<>();
        final List<String> calls=new ArrayList<>();
        protected URLConnection openConnection(URL request){
            return new CampusHttpCheck.Fake(request){
                private String bodyText;
                @Override String response(){
                    if(bodyText==null)try{bodyText=getFixture(request.toString());}catch(Exception error){bodyText="DENIED";}
                    return bodyText;
                }
            };
        }
        String getFixture(String url)throws Exception{
            String prefix="https://sports.sjtu.edu.cn/venue/personal/personalOrderDetail?orderId=";
            if(!url.startsWith(prefix))throw new AssertionError("Only personal details");
            String key=url.substring(prefix.length());calls.add(key);
            if(!responses.containsKey(key))throw new java.io.IOException("Offline");
            return new JSONObject().put("data",responses.get(key)).toString();
        }
    }
    static JSONObject detail(String id,String venue)throws Exception{
        return new JSONObject().put("pOrderid",id).put("venuename",venue).put("mobile","sensitive-fixture")
            .put("writeCode","sensitive-fixture").put("space",new JSONArray().put(new JSONObject()
              .put("scheduleDate","2031-01-04 00:00:00").put("scheduleTime","18:00—19:00")
              .put("subSitename","健身房").put("scheduleId","detail-only")));
    }
    public static void main(String[] args)throws Exception{
        Client client=new Client();
        URL.setURLStreamHandlerFactory(protocol->protocol.equals("https")?client:null);
        CampusHttp transport=new CampusHttp(new JSONObject());
        LocalDate today=LocalDate.parse("2031-01-03");
        JSONArray rows=new JSONArray();
        String[] venues={"学生中心","霍英东","子衿街"};
        for(int i=0;i<3;i++){
            rows.put(order("test"+i,1));client.responses.put("test"+i,detail("test"+i,venues[i]));
        }
        rows.put(order("cancel",2)).put(order("past",1).put("scDate","2030-12-31"))
            .put(order("done",19)).put(order("full",1).put("venuename","完整场馆").put("spaceInfo","场地 ９ 08：00～09：00"));
        CampusData.Batch old=VenueData.parse(rows);
        CampusData.Batch b=VenueData.read(rows,transport,today);
        check(client.calls.equals(Arrays.asList("test0","test1","test2","full")),"Field number alone also needs project lookup; only incomplete current orders need read-only details");
        check(!b.events.toString().contains("sensitive-fixture"),"Personal contact and admission code must not enter records");
        for(int i=0;i<3;i++){
            JSONObject event=b.events.getJSONObject(i);
            check(event.getString("title").equals(venues[i]+" · 健身房"),"Matched official name and sub-site");
            check(event.getString("startsAt").equals("2031-01-04T10:00:00Z")&&event.getString("endsAt").equals("2031-01-04T11:00:00Z"),"Shanghai range independent of date midnight");
            check(old.events.getJSONObject(i).getString("id").equals(event.getString("id")),"Legacy list ID retained");
        }
        long now=Instant.parse("2031-01-03T03:00:00Z").toEpochMilli();
        JSONObject r=CampusData.merge(new JSONObject(),old,new JSONObject(),now);
        r=CampusData.merge(r,b,new JSONObject(),now);
        check(r.getJSONArray("campusEvents").length()==rows.length(),"No duplicate legacy cards");
        JSONObject first=r.getJSONArray("campusEvents").getJSONObject(0);
        check(ImportReview.pending(first),"Recovered data still requires review");
        r=ImportReview.confirm(r,first.getString("id"),new JSONObject(first.toString()).put("title","已核对的学生中心"),now);
        client.responses.clear();client.responses.put("test1",detail("unrelated","另一条预约"));
        b=VenueData.read(rows,transport,today);
        check(!b.events.toString().contains("另一条预约"),"Never use another order's detail");
        r=CampusData.merge(r,b,new JSONObject(),now);
        first=r.getJSONArray("campusEvents").getJSONObject(0);
        check(!ImportReview.pending(first)&&first.optString("title").equals("已核对的学生中心"),"Detail failure preserves reviewed values");
        client.responses.put("test0",detail("test0","新场馆"));
        r=CampusData.merge(r,VenueData.read(rows,transport,today),new JSONObject(),now);
        check(ImportReview.pending(r.getJSONArray("campusEvents").getJSONObject(0)),"Changed detail needs review again");
        JSONObject multiple=detail("multi","场馆");
        multiple.getJSONArray("space").put(new JSONObject().put("scheduleDate","2031-01-05").put("scheduleTime","9:00-10:00").put("subSitename","二号场"));
        client.responses.put("multi",multiple);
        b=VenueData.read(new JSONArray().put(order("multi",1)),transport,today);
        check(b.events.length()==2&&b.events.getJSONObject(1).getString("startsAt").equals("2031-01-05T01:00:00Z"),"Multiple actual detail slots and dates");
        check(VenueData.parse(new JSONArray().put(multiple)).events.getJSONObject(0).getString("title").equals("场馆 · 健身房"),"Singular space in list");
        client.responses.put("void",detail("void","关闭").put("orderstateid",2));
        b=VenueData.read(new JSONArray().put(order("void",1)),transport,today);
        check(b.events.getJSONObject(0).getString("status").equals("cancelled"),"Details can revoke an order");
        JSONObject partial=detail("part","学生中心");
        partial.getJSONArray("space").getJSONObject(0).remove("scheduleTime");
        client.responses.put("part",partial);
        b=VenueData.read(new JSONArray().put(order("part",1).put("spaceInfo","20:00-21:00")),transport,today);
        check(b.events.getJSONObject(0).getString("startsAt").equals("2031-01-04T12:00:00Z"),"List range survives details with only a name");
        JSONObject noName=detail("blank","");
        b=VenueData.read(new JSONArray().put(noName),transport,today);
        check(b.events.getJSONObject(0).getBoolean("venueIncomplete"),"A generic sub-site alone is not a venue name");
        client.calls.clear();
        JSONObject gym=order("gym",1).put("venuename","学生中心").put("venueAddress","校园地址")
            .put("spaceInfo","健身房 场地1 (21:00-22:00)");
        JSONArray personal=new JSONArray().put(gym)
            .put(order("expired",8).put("venuename","其他场馆").put("spaceInfo","健身房 场地1 (21:00-22:00)"))
            .put(order("cancelled",2).put("venuename","学生中心").put("spaceInfo","健身房 场地1 (21:00-22:00)"));
        b=VenueData.read(personal,transport,today);
        JSONObject booked=b.events.getJSONObject(0);
        check(booked.getString("title").equals("学生中心 · 健身房 场地1"),"Preserve project and field before range");
        check(!booked.optBoolean("venueIncomplete")&&booked.getString("startsAt").equals("2031-01-04T13:00:00Z")
            &&booked.getString("endsAt").equals("2031-01-04T14:00:00Z"),"Correct local range");
        check(client.calls.isEmpty()&&b.events.getJSONObject(1).getString("status").equals("cancelled")
            &&b.events.getJSONObject(2).getString("status").equals("cancelled"),"No extra lookup or cancelled slot leakage");
        JSONObject minimal=order("gym",1).put("venuename","学生中心").put("spaceInfo","21:00-22:00");
        JSONObject legacy=CampusData.merge(new JSONObject(),VenueData.parse(new JSONArray().put(minimal)),new JSONObject(),now);
        String oldId=legacy.getJSONArray("campusEvents").getJSONObject(0).getString("id");
        JSONObject updated=CampusData.merge(legacy,VenueData.read(new JSONArray().put(gym),transport,today),new JSONObject(),now);
        JSONObject enriched=updated.getJSONArray("campusEvents").getJSONObject(0);
        check(updated.getJSONArray("campusEvents").length()==1&&enriched.getString("id").equals(oldId)&&enriched.getString("title").contains("场地1"),"Upgrade in place");
        updated=ImportReview.confirm(updated,oldId,new JSONObject(enriched.toString()).put("title","自定义运动"),now);
        updated=CampusData.merge(updated,VenueData.read(new JSONArray().put(minimal),transport,today),new JSONObject(),now);
        check(updated.getJSONArray("campusEvents").getJSONObject(0).getString("title").equals("自定义运动"),"Temporary detail outage preserves reviewed project");
        JSONObject rich=detail("gym","学生中心");
        rich.getJSONArray("space").getJSONObject(0).put("siteName","健身房").put("subSitename","场地1").put("scheduleTime","21:00-22:00");
        client.responses.put("gym",rich);
        JSONObject refreshed=VenueData.read(new JSONArray().put(minimal),transport,today).events.getJSONObject(0);
        check(client.calls.contains("gym")&&refreshed.getString("title").equals(booked.getString("title")),"Building and time alone trigger structured project lookup");
        JSONObject multi=order("mixed",1).put("venueName","体育馆").put("spaceInfo","羽毛球 场地2（17：00～18：00）<br>乒乓球 3号桌 (19:00-20:00)");
        b=VenueData.parse(new JSONArray().put(multi));
        check(b.events.length()==2&&b.events.getJSONObject(0).getString("title").equals("体育馆 · 羽毛球 场地2")
            &&b.events.getJSONObject(1).getString("title").equals("体育馆 · 乒乓球 3号桌"),"Each time keeps its own project");
        JSONObject unsafe=order("privacy",1).put("venueName","体育馆").put("spaceInfo","入场码 123456 (21:00-22:00)");
        check(!VenueData.parse(new JSONArray().put(unsafe)).events.toString().contains("123456"),"No admission secrets");
        System.out.println("PASS VenueDetailCheck: "+checks+" checks");
    }
}
