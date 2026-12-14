package cn.qike.dou;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Drive the real reader, cooldown and notice with screen pixels, not just counts. */
public final class ZeroTest {
    static int checks;
    static void check(boolean ok, String what) {
        if(!ok)throw new AssertionError(what);
        checks++;
    }
    static void read(DotReader reader,DotTest.Frame frame){
        reader.read(frame.data,frame.width,frame.height,frame.stride,4,0,0,0,100);
    }
    public static void main(String[] args)throws Exception{
        BufferedImage source=ImageIO.read(new File(args[1])); // left zero, right one
        BufferedImage zero=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<source.getHeight();y++){
            for(int x=0;x<source.getWidth();x++){
                int sx=x>2100 && x<2320 && y>108 && y<180 ? source.getWidth()-1-x : x;
                zero.setRGB(x,y,source.getRGB(sx,y));
            }
        }
        for(int h:new int[]{480,540,720,1080}){
            int w=Math.round(2608f*h/1200);
            for(boolean mirror:new boolean[]{false,true}){
                int side=mirror?0:1;
                DotTest.Frame one=new DotTest.Frame(source,w,h,mirror,0,0);
                DotTest.Frame empty=new DotTest.Frame(zero,w,h,mirror,0,0);
                DotTest.Frame blank=new DotTest.Frame(source,w,h,mirror,0,0);
                blank.fill(0x1f335dff);
                for(int confirmations=1;confirmations<=4;confirmations++){
                    DotReader reader=new DotReader();
                    RecognitionNotice notice=new RecognitionNotice();
                    Cooldown clock=new Cooldown();
                    clock.configure(15000,confirmations);
                    for(int i=0;i<=245;i++){
                        long now=i*80L;
                        read(reader,i<10?one:empty);
                        check(reader.count[side]==(i<10?1:0)&&reader.count[1-side]==0,"wrong count "+h+" "+side);
                        check(notice.check(now,reader.count[0],reader.count[1],2,-1,false,false).isEmpty(),"zero warned");
                        clock.update(reader.count[side],now,true,true,true);
                        if(i>=9+confirmations){
                            check(clock.count()==0,"zero forgotten");
                            check(clock.remaining(now)==Math.max(0,15800-now),"one to zero timer");
                        }
                    }
                    clock.reset();
                    notice.reset();
                    for(int i=0;i<90;i++){
                        long now=i*80L;
                        read(reader,i<10?one:blank);
                        if(i>=10)check(reader.count[0]==-1&&reader.count[1]==-1,"unreadable became zero");
                        String alert=notice.check(now,reader.count[0],reader.count[1],2,-1,false,false);
                        notice.overlay(alert,clock.count()>=0,"");
                        check(i<73?alert.isEmpty():alert.equals(RecognitionNotice.DOTS),"wrong missing reminder");
                        clock.update(reader.count[side],now,true,true,reader.count[1-side]>=0);
                        check(clock.remaining(now)==0,"obstruction started a timer");
                    }
                    check(clock.count()==-1,"lost count must be unknown");
                    for(int i=90;i<100;i++){
                        read(reader,empty);
                        check(notice.check(i*80L,reader.count[0],reader.count[1],2,-1,false,false).isEmpty(),"warning persisted");
                        clock.update(reader.count[side],i*80L,true,true,true);
                        check(clock.remaining(i*80L)==0,"reacquired zero must not imply a spend");
                    }
                    check(clock.count()==0,"zero after obstruction");
                }
            }
        }
        System.out.println("ZeroTest OK: "+checks+" checks, four resolutions, both sides, 1-4 confirmations");
    }
}
