package cn.qike.dou;

import java.nio.ByteBuffer;

/** Local watchdog. A menu with a healthy stream should never need a reconnect. */
final class FrameHealth {
    private long lastFrame,blackSince=-1,nextAttempt;
    private int attempts;
    static final String STALLED="没有新帧", BLACK="画面全黑", SEARCH="寻找奥义点";
    String state=SEARCH;
    void reset(long now,boolean retry) {
        lastFrame=now;
        blackSince=-1;
        state=SEARCH;
        if(!retry){attempts=0;nextAttempt=now;}
    }
    boolean check(long now, boolean frame, boolean black, boolean hud){
        if(frame){
            lastFrame=now;
            if(!black||hud)blackSince=-1;
            else if(blackSince<0)blackSince=now;
            if(hud){attempts=0;nextAttempt=now;}
        }
        state=now-lastFrame>=2300?STALLED:blackSince>=0&&now-blackSince>=3000?BLACK:SEARCH;
        if(state==SEARCH || attempts>=2 || now<nextAttempt)return false;
        attempts++;
        nextAttempt=now+10000;
        return true;
    }
    static boolean isBlack(ByteBuffer buf,int width,int height,int stride,int pixel){
        // Sparse probes outside our overlays, only when neither side is readable.
        for(int y=1;y<=4;y++){
            int base=buf.position()+(height*y/5)*stride;
            for(int x=1;x<=6;x++){
                int i=base+(width*x/7)*pixel;
                if(i+2>=buf.limit() || (buf.get(i)&255)>11 || (buf.get(i+1)&255)>11 ||
                        (buf.get(i+2)&255)>11)return false;
            }
        }
        return true;
    }
}
