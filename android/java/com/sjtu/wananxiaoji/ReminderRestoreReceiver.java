package com.sjtu.wananxiaoji;
import android.content.*;
/** System broadcasts restore local alarms after reboot, clock changes or package upgrade. */
public final class ReminderRestoreReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!PrivacyGate.accepted(context)){PrivacyGate.pauseTasks(context);return;}
        ReminderScheduler.reschedule(context);AgendaWidget.updateAll(context);
        CampusSync.scheduleJob(context);HealthArchive.schedule(context);
    }
}
