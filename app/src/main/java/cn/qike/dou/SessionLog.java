package cn.qike.dou;

import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.Locale;

/** Process-local ring. No frames, template, or recognized text are stored here. */
final class SessionLog {
    static volatile boolean running;
    static volatile boolean calibrating;
    static volatile String warning="";
    static volatile String stats="暂无识别记录";
    private static final ArrayDeque<String> entries=new ArrayDeque<>();
    private static long started;
    static synchronized void begin(){
        entries.clear();
        started=SystemClock.elapsedRealtime();
        stats="等待横屏画面";
        warning="";
        running=true;
        note("系统已授权画面采集");
    }
    static synchronized void note(String line){
        if(entries.size()>=120)entries.removeFirst();
        long t=SystemClock.elapsedRealtime()-started;
        entries.addLast(String.format(Locale.US,"%02d:%02d.%d   %s",t/60000,t/1000%60,t/100%10,line));
    }
    static synchronized String read(){
        StringBuilder sb=new StringBuilder();
        for(String s:entries)sb.append(s).append('\n');
        return sb.length()==0?"暂无事件":sb.toString();
    }
    static synchronized void clear(){ entries.clear();if(!running)stats="暂无识别记录"; }
}
