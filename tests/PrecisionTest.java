package cn.qike.dou;

import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;

public final class PrecisionTest implements SharedPreferences {
    private final Map<String,Object> prefs=new HashMap<>();
    private int checks;
    public int getInt(String k,int fallback){return (int)prefs.getOrDefault(k,fallback);}
    public boolean getBoolean(String k,boolean fallback){return (boolean)prefs.getOrDefault(k,fallback);}
    public String getString(String k,String fallback){return (String)prefs.getOrDefault(k,fallback);}

    private void checkDefaultStyle(){
        Options defaults=new Options(this);
        if(!"木头替身".equals(Options.STYLES[defaults.style]) || defaults.precision!=1
                || defaults.size!=100 || !"styleSize5".equals(defaults.sizeKey))
            throw new AssertionError("Fresh install should use wood at 100% with one decimal");
        checks++;
        prefs.put("size",130);
        prefs.put("precision",2);
        Options upgraded=new Options(this);
        if(upgraded.style!=Options.WOOD || upgraded.size!=100 || upgraded.precision!=1)
            throw new AssertionError("Legacy shared size or precision leaked into wood");
        checks++;
        prefs.clear();
    }

    private void check(int regular,int wood){
        for(int i=0;i<Options.STYLES.length;i++){
            prefs.put("style",i);
            Options settings=new Options(this);
            if(settings.style!=i || settings.regularPrecision!=regular || settings.woodPrecision!=wood
                    || settings.precision!=(i==5?wood:regular))
                throw new AssertionError(Options.STYLES[i]+" "+prefs);
            checks++;
        }
    }
    public static void main(String[] args){
        PrecisionTest test=new PrecisionTest();
        test.checkDefaultStyle();
        test.check(1,1);
        test.prefs.put("decimals",false);
        test.check(1,1);
        test.prefs.put("decimals",true);
        test.check(2,1);
        for(int i=0;i<=2;i++){
            test.prefs.clear();
            test.prefs.put("woodPrecision",i);
            test.check(1,i);
            test.prefs.clear();
            test.prefs.put("precision",i);
            test.check(i,1);
            for(int j=0;j<=2;j++){
                test.prefs.put("woodPrecision",j);
                test.check(i,j);
            }
        }
        System.out.println("PrecisionTest OK: "+test.checks+" checks");
    }
}
