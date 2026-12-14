package cn.qike.dou;

/** Single capture thread. We never infer a side from the absence of the other name. */
public final class SideLock {
    private int own=-1, pending=-1, seen;
    private long lastMatch, next, lastHud=-1;
    public void clear(){
        own=pending=-1;
        seen=0;
        next=lastMatch=0;
        lastHud=-1;
    }
    public boolean due(long now,boolean hud) {
        if(lastHud>=0 && now-lastHud>=1600) clear();
        else if(lastHud>=0 && now-lastHud>=400) next=0;
        if(!hud)return false;
        lastHud=now;
        return now>=next;
    }
    public void observe(long now,int match){
        if(match<0){
            pending=-1;seen=0;
            if(now-lastMatch>2800)own=-1;
        }else{
            // A conflicting observation immediately hides the old side.
            if(match!=own)own=-1;
            if(pending!=match){pending=match;seen=0;}
            if(++seen>=2){own=match;lastMatch=now;}
        }
        next=now+(own>=0 ? 1250 : match>=0 ? 260 : 720);
    }
    public int enemy(){return own<0?-1:1-own;}
    // A conflicting first match must stop a held timer before side confirmation.
    int pendingEnemy(){return pending<0?-1:1-pending;}
}
