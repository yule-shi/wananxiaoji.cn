package com.sjtu.wananxiaoji;
import android.app.job.*;
import java.util.concurrent.Future;
public final class HealthJob extends JobService {
    private Future<?> work;
    @Override public boolean onStartJob(JobParameters p){
        if(!Consent.has(this,"history"))return false;
        
        work=HealthArchive.executor.submit(()->{try{HealthArchive.sync(getApplicationContext(),false);}finally{if(!Thread.currentThread().isInterrupted())jobFinished(p,false);}});return true;
    }
    @Override public boolean onStopJob(JobParameters p){if(work!=null)work.cancel(true);return true;}
}
