package cn.qike.dou;
import java.io.*;
import java.nio.*;
import java.util.*;

/**
 * Desktop-only regression for the supplied three-round 960x448 recording.
 * Times in ms are independent observations from the original video PTS.
 * In a second pass exchange only the in-memory name bands after the first round.
 */
public final class MatchTest {
    static final int[] START={14967,75467,125300};
    static final int[] L={109700,152200,168700,189967};
    static final int[] R={23733,90500,107000,142533,157633,172833,187833};
    final Cooldown[] timer={new Cooldown(),new Cooldown()};
    static final String reference=TestName.video();
    final NameReader names=new NameReader(reference);
    final DotReader dots=new DotReader();
    final SideLock sides=new SideLock();
    final RoundReader rounds=new RoundReader();
    final int interval,phase;
    long next,clock,lastHud=-1;
    int open,errors,left,right,zeros,shown,wrong,missedSide,invalid;
    int[] firstDelay={0,0},confirmDelay={0,0};
    final boolean swap;
    MatchTest(int interval,int phase,boolean swap){
        this.interval=interval;this.phase=phase;this.swap=swap;next=phase;
    }
    void accept(ByteBuffer data,int w,int h,long now){
        if(now<next)return;
        next+=interval;
        if(next<=now)next=now+interval;
        dots.read(data,w,h,w*4,4,0,0,0,100);
        boolean hud=dots.count[0]>=0||dots.count[1]>=0;
        if(hud)lastHud=now;
        if(now>=clock&&RoundReader.watch(now,lastHud,interval,timer[0],timer[1])){
            clock=now+200;
            if(rounds.started(data,w,h,w*4,4,now)){
                timer[0].reset();timer[1].reset();sides.clear();
                if(timer[0].remaining(now)!=0||timer[1].remaining(now)!=0)errors++;
                if(open>=3||now<START[open] || now>START[open]+1600)errors++;
                open++;
            }
        }
        boolean switched=swap && now>=74000;
        if(sides.due(now,hud))sides.observe(now,names.identify(data,w,h,w*4,4));
        if(sides.enemy()>=0&&sides.enemy()!=(switched?1:0))wrong++;
        for(int side=0;side<2;side++){
            Cooldown cd=timer[side];
            String before=cd.event();
            cd.update(dots.count[side],now,true,true,dots.count[1-side]>=0);
            if(before==cd.event())continue;
            if(cd.event().contains("已过滤")||cd.event().contains("冷却中"))invalid++;
            if(!cd.event().contains("开始计时"))continue;
            int[] expected=side==0?L:R;
            int i=side==0?left++:right++;
            long start=now+cd.remaining(now)-15000;
            if(i>=expected.length||Math.abs(start-expected[i])>550)errors++;
            if(i<expected.length){
                firstDelay[side]=Math.max(firstDelay[side],(int)(start-expected[i]));
                confirmDelay[side]=Math.max(confirmDelay[side],(int)(now-expected[i]));
            }
            if(side==1&&cd.event().startsWith("1→0"))zeros++;
            if(sides.enemy()==side)shown++;
            if(sides.enemy()<0)missedSide++;
        }
    }
    boolean report(){
        boolean ok=open==3&&left==L.length&&right==R.length&&zeros==3&&wrong==0&&errors==0
                &&missedSide==0&&shown==(swap?6:4)&&invalid==0;
        System.out.printf(Locale.US,"%s %dms phase=%d swapped=%s round=%d L=%d R=%d zero=%d visible=%d wrongSide=%d unknown=%d extraDrops=%d timeErrors=%d latestStart=%d/%d latestConfirm=%d/%d%n",
                ok?"PASS":"CHECK",interval,phase,swap,open,left,right,zeros,shown,wrong,missedSide,invalid,errors,
                firstDelay[0],firstDelay[1],confirmDelay[0],confirmDelay[1]);
        return ok;
    }
    public static void main(String[] args) throws Exception{
        int w=Integer.parseInt(args[0]),h=Integer.parseInt(args[1]);
        int gap=Integer.parseInt(args[3]);
        int trials=4;
        MatchTest[] normal=new MatchTest[trials],flip=new MatchTest[trials];
        for(int i=0;i<trials;i++){
            normal[i]=new MatchTest(gap,gap*i/trials,false);
            flip[i]=new MatchTest(gap,gap*i/trials,true);
        }
        byte[] bytes=new byte[w*h*4],tmp=new byte[w*2];
        ByteBuffer data=ByteBuffer.wrap(bytes);
        int frames=0;
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        while(true){
            long t;
            try{t=in.readLong();in.readFully(bytes,0,w*(h/5)*4);}catch(EOFException done){break;}
            frames++;
            for(MatchTest test:normal)test.accept(data,w,h,t);
            if(t>=74000){
                int a=Math.round(w*.5f-h*.85f),b=w/2+Math.round(h*.14f),len=Math.round(.71f*h)*4;
                for(int y=0;y<h*.077f;y++){
                    int i=(w*y+a)*4,j=(w*y+b)*4;
                    System.arraycopy(bytes,i,tmp,0,len);
                    System.arraycopy(bytes,j,bytes,i,len);
                    System.arraycopy(tmp,0,bytes,j,len);
                }
            }
            for(MatchTest test:flip)test.accept(data,w,h,t);
        }
        boolean ok=frames==6150;
        System.out.println("frames="+frames+" height="+h);
        for(MatchTest test:normal)ok&=test.report();
        for(MatchTest test:flip)ok&=test.report();
        if(!ok)throw new AssertionError("Check event alignment and side locks");
    }
}
