package com.sjtu.wananxiaoji;
import android.content.*;
/** PendingIntent receiver: revalidates current records, including completion/deletion. */
public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!PrivacyGate.accepted(context))return;
        String key=intent.getStringExtra("key");if(key!=null)ReminderScheduler.receive(context,key);
    }
}
