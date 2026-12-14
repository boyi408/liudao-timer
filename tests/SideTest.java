package cn.qike.dou;
public class SideTest {
    static void check(boolean value) { if(!value) throw new AssertionError(); }
    public static void main(String[] args) {
        SideLock side=new SideLock();
        check(side.due(0,true));
        side.observe(0,1);
        check(side.enemy()==-1&&!side.due(200,true));
        check(side.due(270,true));
        side.observe(270,1);
        check(side.enemy()==0);
        check(side.due(1530,true));side.observe(1530,0);
        check(side.enemy()==-1);side.observe(1800,0);
        check(side.enemy()==1);
        side.observe(3100,-1);check(side.enemy()==1);
        side.observe(4650,-1);check(side.enemy()==-1);
        side.observe(5000,0);side.observe(5300,0);
        check(side.enemy()==1);
        side.due(5400,true);side.due(7000,false);check(side.enemy()==-1);
        System.out.println("SideTest OK");
    }
}
