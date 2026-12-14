package com.sjtu.wananxiaoji;

/** Clock starts at the user's explicit tap in an unlocked, interactive Activity.
 * Never count lock-screen lighting or an ambient display. Missing coverage is unknown. */
final class NightIntervals {
    static final long LIMIT=300000L;
    private long last,total;
    private boolean interactive=true,unlocked=true,invalid,paused;
    NightIntervals(long start){last=start;}
    void event(long at,int type){
        if(at<last){invalid=true;return;}
        if(interactive&&unlocked)total+=at-last;
        last=at;
        switch(type){
            case 15: interactive=true;break; // SCREEN_INTERACTIVE
            case 16: interactive=false;paused=true;break;
            case 17: unlocked=false;paused=true;break;
            case 18: unlocked=true;break;
            case 26: case 27:invalid=true;break; // shutdown, startup
            default:break;
        }
    }
    long duration(long end){
        if(invalid||end<last||!paused)return -1;
        return total+((interactive&&unlocked)?end-last:0);
    }
    static int verdict(long ms){return ms<0?-1:ms>LIMIT?0:1;}
}
