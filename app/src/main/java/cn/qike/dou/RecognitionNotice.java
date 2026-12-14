package cn.qike.dou;

/** One instance on the sampling thread. Missing is -1, never zero. */
final class RecognitionNotice {
    static final String DOTS="未识别奥义点", LEFT="未识别左侧奥义点", RIGHT="未识别右侧奥义点", NAME="未识别到昵称";
    // During a brief gap the window keeps its shape, without a badge or a fake 0.
    static final String PENDING="";
    static final long BATTLE_WARNING_MS=5_000L;
    private long lostLeft=-1, lostRight=-1, lostName=-1;
    private int lastSide=-1;
    private boolean located;

    void reset(){newRound();located=false;}
    void newRound(){
        lostLeft=lostRight=lostName=-1;
        lastSide=-1;
    }
    private static long since(long now,long previous,boolean missing){
        return !missing?-1:previous<0?now:previous;
    }
    private boolean expired(long now,long start){
        return start>=0&&now-start>=(located?BATTLE_WARNING_MS:Cooldown.HUD_GRACE_MS);
    }
    String check(long now,int left,int right,int selected,int pendingEnemy,boolean activeL,boolean activeR){
        boolean blank=left<0&&right<0;
        lostLeft=since(now,lostLeft,left<0);
        lostRight=since(now,lostRight,right<0);
        lostName=since(now,lostName,!blank&&selected<0);
        // Keep a previously confirmed opponent's active clock through nickname
        // loss, but never use an unconfirmed name to start showing a new side.
        if(selected>=0)lastSide=selected;
        else if((pendingEnemy>=0&&pendingEnemy!=lastSide) ||
                (!blank&&!(lastSide==0&&activeL||lastSide==1&&activeR)))lastSide=-1;
        if(blank){
            boolean ticking=lastSide==0?activeL:lastSide==1?activeR:lastSide==2&&(activeL||activeR);
            if(ticking)return "";
            if(expired(now,lostLeft)&&expired(now,lostRight))return DOTS;
        }
        boolean l=!activeL&&expired(now,lostLeft),r=!activeR&&expired(now,lostRight);
        if(lastSide<0)return expired(now,lostName)?NAME:"";
        if(l&&lastSide!=1)return LEFT;
        if(r&&lastSide!=0)return RIGHT;
        return "";
    }
    int displaySide(){return lastSide;}
    String overlay(String problem,boolean confirmed,String diagnostic){
        if(confirmed)located=true;
        if(FrameHealth.BLACK.equals(diagnostic)||FrameHealth.STALLED.equals(diagnostic))return diagnostic;
        if(!problem.isEmpty())return problem;
        return located?PENDING:FrameHealth.SEARCH;
    }
    static String help(String problem){
        if(problem.isEmpty())return "";
        if(problem.equals(NAME))return "未识别到昵称。可在通知栏选择左侧或右侧，或在首页选择「看双方」。";
        return problem+"。若横屏对战中仍无法识别，请重新校准。";
    }
}
