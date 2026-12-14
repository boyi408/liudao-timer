package cn.qike.dou;

import java.nio.ByteBuffer;

public final class FrameTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        FrameHealth f=new FrameHealth();
        f.reset(0,false);
        for(int i=0;i<90000;i+=80)check(!f.check(i,true,false,false));
        check(!f.check(92000,false,false,false));
        check(f.check(92300,false,false,false)&&f.state==FrameHealth.STALLED);
        f.reset(92300,true);
        check(!f.check(95500,false,false,false));
        check(f.check(102300,false,false,false));
        f.reset(102300,true);
        check(!f.check(115000,false,false,false));
        check(!f.check(115010,true,false,true));
        check(!f.check(115020,true,true,false));
        check(f.check(118020,true,true,false)&&f.state==FrameHealth.BLACK);
        ByteBuffer b=ByteBuffer.allocate(540*4800);
        check(FrameHealth.isBlack(b,1174,540,4800,4));
        b.put(108*4800+(1174/7)*4,(byte)100);
        check(!FrameHealth.isBlack(b,1174,540,4800,4));
        System.out.println("FrameTest OK");
    }
}
