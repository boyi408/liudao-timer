package cn.qike.dou;
import java.io.*;
import java.nio.*;
import java.util.*;
/** Feed RGBA rows for the upper fifth of source video, one frame at a time. */
public final class VideoTest {
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        int width=Integer.parseInt(args[0]),height=Integer.parseInt(args[1]);
        double fps=Double.parseDouble(args[2]);
        int gap=Integer.parseInt(args[3]);
        byte[] data=new byte[width*height*4];
        ByteBuffer pixels=ByteBuffer.wrap(data);
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        NameReader names=new NameReader(TestName.video());
        DotReader reader=new DotReader();
        SideLock lock=new SideLock();
        Cooldown l=new Cooldown(),r=new Cooldown();
        int[] miss=new int[2];
        int prevA=-3,prevB=-3,prevSide=-3,read=0,f=0;
        long previous=-1;
        boolean verbose=gap==0;
        long next=0;
        RoundReader rounds=new RoundReader();
        long clockDue=0,lastHud=-1;
        for(;;f++){
            long t;
            try{t=in.readLong();in.readFully(data,0,width*(height/5)*4);}catch(EOFException ex){break;}
            if(t<=previous)t=previous+Math.round(1000/fps);
            if(previous>=0&&t-previous>120)System.out.printf("video gap %.3fs to %.3fs%n",previous/1000.,t/1000.);
            previous=t;
            if(t<next)continue;
            next+=gap;
            if(gap>0&&next<=t)next=t+gap;
            reader.read(pixels,width,height,width*4,4,0,0,0,100);
            int a=reader.count[0],b=reader.count[1];
            if(verbose && (prevA!=a||prevB!=b)){
                System.out.printf("  probes %.2fs %.1f,%.1f %.1f,%.1f%n",t/1000.,reader.x[0],reader.y[0],reader.x[4],reader.y[4]);
            }
            if(a>=0||b>=0)lastHud=t;
            if(t>=clockDue&&RoundReader.watch(t,lastHud,gap,l,r)){
                clockDue=t+200;
                if(rounds.started(pixels,width,height,width*4,4,t)){
                    l.reset();r.reset();lock.clear();
                    if(l.remaining(t)!=0||r.remaining(t)!=0)throw new AssertionError("stale timer in new round");
                    System.out.printf("%6.2fs  Round start reset%n",t/1000.);
                }
            }
            if(a<0)miss[0]++;
            if(b<0)miss[1]++;
            read++;
            if(lock.due(t,a>=0||b>=0))lock.observe(t,names.identify(pixels,width,height,width*4,4));
            String p=l.event(),q=r.event();
            l.update(a,t,true,true,b>=0);r.update(b,t,true,true,a>=0);
            if((verbose&&(prevA!=a||prevB!=b))||p!=l.event()||q!=r.event()||lock.enemy()!=prevSide){
                System.out.printf("%6.2fs  raw %2d %2d  stable %2d %2d  enemy %2d  name %d/%d  %s %s%n",
                        t/1000.,a,b,l.count(),r.count(),lock.enemy(),names.scores[0],names.scores[1],
                        p==l.event()?"":"L "+l.event(),q==r.event()?"":"R "+r.event());
            }
            prevA=a;prevB=b;prevSide=lock.enemy();
        }
        System.out.printf("h=%d %d frames, %d samples, uncertain L=%d R=%d%n",height,f,read,miss[0],miss[1]);
    }
}
