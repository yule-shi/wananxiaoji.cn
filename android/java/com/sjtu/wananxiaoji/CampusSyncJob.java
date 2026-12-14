package com.sjtu.wananxiaoji;
import android.app.job.*;
import java.util.concurrent.Future;
public final class CampusSyncJob extends JobService {
    private Future<?> current;
    @Override public boolean onStartJob(JobParameters params){
        if(!Consent.has(this,"campus"))return false;
        
        current=CampusSync.sync(this,null,null,message->new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{if(current!=null){current=null;jobFinished(params,false);}}));return current!=null;
    }
    @Override public boolean onStopJob(JobParameters params){Future<?> task=current;current=null;if(task!=null)task.cancel(true);return true;}
}
