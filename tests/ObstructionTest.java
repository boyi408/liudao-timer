package cn.qike.dou;

/** Long simultaneous occlusions, partial recovery and conflicting sides. */
public final class ObstructionTest {
    private static int checks;
    private static void require(boolean good,String cause){
        checks++;
        if(!good)throw new AssertionError(cause);
    }
    private static void covered(int duration,int step,int confirmations,int selected){
        Cooldown l=new Cooldown(),r=new Cooldown();
        RecognitionNotice n=new RecognitionNotice();
        l.configure(duration,confirmations);
        r.configure(duration,confirmations);
        // The two players spend at different times before both rows disappear.
        for(int t=0;t<3000;t+=step){
            int a=t<1000?1:0,b=t<2000?3:2;
            l.update(a,t,true,true,true);
            r.update(b,t,true,true,true);
            n.check(t,a,b,selected,-1,l.remaining(t)>0,r.remaining(t)>0);
            n.overlay("",l.count()>=0||r.count()>=0,"");
        }
        int le=(1000+step-1)/step*step+duration,re=(2000+step-1)/step*step+duration;
        int shownEnd=selected==0?le:re;
        for(int t=3000;t<=25000;t+=step){
            l.update(-1,t,true,true,false);
            r.update(-1,t,true,true,false);
            long a=l.remaining(t),b=r.remaining(t);
            require(a==Math.max(0,le-t)&&b==Math.max(0,re-t),"deadline drift");
            if(t>=6000)require(l.count()<0&&r.count()<0,"stale count");
            int choice=selected==2||t<4600?selected:-1;
            String issue=n.check(t,-1,-1,choice,-1,a>0,b>0);
            require(n.displaySide()==selected,"wrong pane");
            require(t<shownEnd?issue.isEmpty():issue.equals(RecognitionNotice.DOTS),"wrong warning time");
            require(RoundReader.watch(t,3000-step,step,l,r)==(t<re),"clock duty");
        }
        for(int f=0;f<confirmations;f++){
            int t=26000+step*f;
            l.update(0,t,true,true,true);
            r.update(1,t,true,true,true);
            require(n.check(t,0,1,selected,-1,false,false).isEmpty(),"recovery");
            require(l.remaining(t)==0&&r.remaining(t)==0,"inferred a spend under cover");
        }
        require(l.count()==0&&r.count()==1,"recovered baseline");
    }
    public static void main(String[] args){
        for(int duration:new int[]{10000,14850,15000,20000})
            for(int step:new int[]{50,80,120,200})for(int frames=1;frames<=4;frames++)
                for(int side=0;side<=2;side++)covered(duration,step,frames,side);
        RecognitionNotice n=new RecognitionNotice();
        n.check(0,1,2,1,1,false,true);
        n.overlay("",true,"");
        n.check(100,-1,-1,-1,-1,false,true);
        require(n.check(8000,2,-1,-1,-1,false,true).isEmpty()&&n.displaySide()==1,"held side");
        require(n.check(9000,2,1,-1,1,false,true).isEmpty()&&n.displaySide()==1,"reconfirmation gap");
        n.check(9500,2,1,-1,0,false,true);
        require(n.displaySide()==-1,"conflicting nickname must stop the old pane");
        n.check(9760,2,1,0,0,false,true);
        require(n.displaySide()==0,"confirmed new side");
        n.newRound();
        require(n.displaySide()==-1,"keep no side after a round change");
        n.check(10000,0,-1,2,-1,false,true);
        require(n.check(15100,0,-1,2,-1,false,true).isEmpty(),"single-side interruption");
        require(n.check(15200,0,-1,2,-1,false,false).equals(RecognitionNotice.RIGHT),"single-side expiry");
        n.reset();
        n.check(0,-1,-1,2,-1,false,false);
        require(n.check(3000,-1,-1,2,-1,false,false).equals(RecognitionNotice.DOTS),"initial prompt");
        require(RecognitionNotice.PENDING.isEmpty(),"no temporary character");
        System.out.println("ObstructionTest OK: "+checks+" checks; 22 s occlusion, expiry, side changes and recovery");
    }
}
