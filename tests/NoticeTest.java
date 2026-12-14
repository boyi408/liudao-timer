package cn.qike.dou;

/** Exercises the overlay contract as well as the sampling thread's warning. */
public final class NoticeTest {
    private static int checks;
    static void check(boolean good){checks++;if(!good)throw new AssertionError("check "+checks);}
    private static final RecognitionNotice n=new RecognitionNotice();
    private static String screen(long t,int l,int r,int side){
        String why=n.check(t,l,r,side,-1,false,false);
        String msg=n.overlay(why,l>=0||r>=0,"");
        check(!msg.contains("—")&&!msg.contains("–"));
        return msg;
    }
    public static void main(String[] args){
        check(screen(0,-1,-1,2).equals(FrameHealth.SEARCH));
        check(n.overlay("",false,FrameHealth.BLACK).equals(FrameHealth.BLACK));
        check(screen(100,0,0,2).equals(RecognitionNotice.PENDING));
        for(int cycle=0;cycle<5;cycle++){
            long start=1000+cycle*10000;
            check(screen(start,-1,-1,-1).equals(RecognitionNotice.PENDING));
            check(screen(start+4999,-1,-1,-1).equals(RecognitionNotice.PENDING));
            check(n.displaySide()==(cycle==0?2:1));
            check(screen(start+5000,-1,-1,-1).equals(RecognitionNotice.DOTS));
            check(screen(start+9000,-1,-1,-1).equals(RecognitionNotice.DOTS));
            check(screen(start+9100,2,0,1).equals(RecognitionNotice.PENDING));
        }
        check(screen(60000,-1,0,2).equals(RecognitionNotice.PENDING));
        check(screen(64999,-1,0,2).equals(RecognitionNotice.PENDING));
        check(screen(65000,-1,0,2).equals(RecognitionNotice.LEFT));
        check(screen(65100,-1,0,1).equals(RecognitionNotice.PENDING));
        check(screen(65200,0,-1,2).equals(RecognitionNotice.PENDING));
        check(screen(70200,0,-1,2).equals(RecognitionNotice.RIGHT));
        check(screen(70300,0,0,2).equals(RecognitionNotice.PENDING));
        check(screen(70400,0,0,-1).equals(RecognitionNotice.PENDING));
        check(screen(75400,0,0,-1).equals(RecognitionNotice.NAME));
        check(screen(75500,1,1,0).equals(RecognitionNotice.PENDING));
        check(screen(75600,-1,-1,0).equals(RecognitionNotice.PENDING));
        check(screen(77200,-1,-1,-1).equals(RecognitionNotice.PENDING));
        check(n.displaySide()==0);
        n.newRound();
        check(n.displaySide()==-1);
        check(screen(78000,-1,-1,-1).equals(RecognitionNotice.PENDING));
        check(screen(78200,1,2,-1).equals(RecognitionNotice.PENDING));
        check(n.displaySide()==-1);
        check(screen(78400,1,2,1).equals(RecognitionNotice.PENDING));
        check(n.displaySide()==1);
        check(n.overlay("",false,FrameHealth.STALLED).equals(FrameHealth.STALLED));
        n.reset();
        check(screen(79000,-1,-1,2).equals(FrameHealth.SEARCH));
        for(int step:new int[]{50,80,120,200})for(int frames=1;frames<=4;frames++){
            Cooldown cd=new Cooldown();
            cd.configure(15000,frames);
            for(int j=0;j<frames;j++)cd.update(1,j*step,true,true);
            for(int j=0;j<frames;j++)cd.update(0,1000+j*step,true,true);
            for(int t=1800;t<4300;t+=step){
                cd.update(-1,t,true,true);
                check(cd.remaining(t)==16000-t&&cd.count()==0);
            }
            for(int j=0;j<frames;j++)cd.update(2,4300+j*step,true,true);
            check(cd.remaining(5200)==10800&&cd.count()==2);
            cd.update(-1,5300,true,true);
            cd.reset();
            for(int j=0;j<frames;j++)cd.update(1,5500+j*step,true,true);
            check(cd.remaining(6300)==0&&cd.count()==1);
            for(int j=0;j<frames;j++)cd.update(0,6400+j*step,true,true);
            check(cd.remaining(7200)==14200);
        }
        System.out.println("NoticeTest OK: "+checks+" checks, 5s in-battle delay, repeated gaps, recovery, zeros, side and round changes");
    }
}
