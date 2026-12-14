package cn.qike.dou;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG=0xff0b111c, SURFACE=0xff141f2e, WELL=0xff1e2d40, EDGE=0xff27374a;
    private static final int WHITE=0xfff3f7ff, DIM=0xffc2d1e6, MINT=0xff60e5c0, INK=0xff08251f;
    private static final int CORAL=0xffff8886, AMBER=0xffffc382;
    private static final int OVER=10, NOTIFY=11, SHARE=12, PICK=13, CALIB=14;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Options o;
    private LinearLayout root,tabs,first,second;
    private TextView start,smallStatus,statusText,history,liveWarning,play;
    private ScrollView scroll;
    private TimerFace preview;
    private Bitmap wallpaper;
    private FrameLayout illustratedStage;
    private int page;
    private boolean wide,active,asking,wasRunning,access,calibrated,matched;
    private boolean showAdvanced,showPosition,showRules,showStyleDetails;
    private long sampleUntil;
    private Dialog sheet;
    private int openSheet;
    private static final int GUIDE=1, PICK_HELP=2, RECORDS=3, LICENSE=4, IMPORTANT=5;
    private static final String PROJECT_URL="https://github.com/boyi408/liudao-timer";
    private static final String FEEDBACK_QQ="1830364203";
    private String version;
    private final String[] titles={"首页","悬浮窗","识别","关于"};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(PackageManager.NameNotFoundException ex){version="";}
        prefs=getSharedPreferences("dou",MODE_PRIVATE);
        // A previous release saved both sets of coordinates even at their default values.
        if(!prefs.contains("calibrated") && prefs.contains("leftX") && prefs.contains("rightX")
                && prefs.contains("leftSpacing") && prefs.contains("rightSpacing")){
            prefs.edit().putBoolean("calibrated",true).apply();
        }
        if(state!=null){
            page=state.getInt("page");asking=state.getBoolean("ask");
            sampleUntil=state.getLong("sample");
            showAdvanced=state.getBoolean("adv");showPosition=state.getBoolean("pos");
            showRules=state.getBoolean("rules");showStyleDetails=state.getBoolean("look");
            openSheet=state.getInt("sheet");
        }
        wide=getResources().getConfiguration().screenWidthDp>=620;
        root=column();root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,win)->{
                Insets f=win.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(f.left,f.top,f.right,f.bottom);return win;
            });
        }
        setContentView(root);
        boolean compact=getResources().getConfiguration().screenWidthDp<380;
        int inset=dp(compact?10:16);
        LinearLayout header=row();header.setPadding(inset,0,inset,0);
        header.setBackgroundColor(0xce0b1323);
        ImageView icon=new ImageView(this);icon.setImageResource(R.mipmap.ic_launcher);
        header.addView(icon,lp(compact?27:32,compact?27:32));
        TextView title=label(getString(R.string.app_name),18,WHITE,true);
        title.setSingleLine(true);
        title.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,TypedValue.COMPLEX_UNIT_SP);
        title.setPadding(dp(compact?5:9),0,dp(4),0);header.addView(title,weight(0,42,1));
        TextView notice=label("注意",14,0xffffa09e,true);
        notice.setSingleLine(true);
        notice.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,TypedValue.COMPLEX_UNIT_SP);
        notice.setGravity(Gravity.CENTER);
        GradientDrawable redRing=shape(0xff331b27,19,0);
        redRing.setStroke(dp(2),0xffff605f);
        notice.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ff6865),redRing,null));
        notice.setOnClickListener(v->openPanel(IMPORTANT));
        LinearLayout.LayoutParams noticeSize=lp(compact?54:62,38);
        noticeSize.rightMargin=dp(compact?6:8);
        header.addView(notice,noticeSize);
        TextView tutorial=label("新手教程",13,MINT,true);
        tutorial.setGravity(Gravity.CENTER);
        tutorial.setCompoundDrawablesWithIntrinsicBounds(R.drawable.book,0,0,0);
        tutorial.setCompoundDrawablePadding(dp(5));tutorial.setSingleLine(true);
        tutorial.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,TypedValue.COMPLEX_UNIT_SP);
        tutorial.setPadding(dp(compact?4:8),0,dp(compact?4:8),0);
        tutorial.setBackground(ripple(0xff14302f,18,0xff275051));
        tutorial.setOnClickListener(v->openPanel(GUIDE));
        header.addView(tutorial,lp(compact?93:108,38));
        root.addView(header,lp(-1,wide?48:60));

        tabs=row();tabs.setPadding(dp(12),0,dp(12),0);
        tabs.setBackgroundColor(0xce0b1323);
        root.addView(tabs,lp(-1,43));
        scroll=new ScrollView(this);
        scroll.setClipToPadding(false);scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        root.addView(scroll,weight(-1,0,1));

        LinearLayout bottom=row();bottom.setBackgroundColor(0xff101a29);
        bottom.setPadding(dp(17),dp(9),dp(17),dp(10));
        smallStatus=label("",13,DIM,false);smallStatus.setMaxLines(2);
        smallStatus.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,TypedValue.COMPLEX_UNIT_SP);
        smallStatus.setPadding(0,0,dp(8),0);bottom.addView(smallStatus,weight(0,46,1));
        start=label("",16,INK,true);start.setGravity(Gravity.CENTER);start.setSingleLine(true);
        start.setAutoSizeTextTypeUniformWithConfiguration(12,16,1,TypedValue.COMPLEX_UNIT_SP);
        start.setOnClickListener(v->startOrStop());bottom.addView(start,lp(wide?218:148,48));
        root.addView(bottom,lp(-1,-2));
    }

    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("page",page);out.putBoolean("ask",asking);out.putLong("sample",sampleUntil);
        out.putBoolean("adv",showAdvanced);out.putBoolean("pos",showPosition);
        out.putBoolean("rules",showRules);out.putBoolean("look",showStyleDetails);
        out.putInt("sheet",openSheet);super.onSaveInstanceState(out);
    }
    @Override protected void onStart(){
        super.onStart();
        wallpaper=SageBackdrop.load(getResources());
        if(wallpaper!=null)root.setBackground(new SageBackdrop(wallpaper,0));
    }
    @Override protected void onStop(){
        // Do not keep either drawable or its bitmap while the game is in front.
        root.setBackgroundColor(BG);
        if(illustratedStage!=null)illustratedStage.setBackground(null);
        illustratedStage=null;
        wallpaper=null;
        super.onStop();
    }
    @Override protected void onResume(){
        super.onResume();active=true;render(true);
        if(openSheet!=0&&sheet==null)openPanel(openSheet);
        main.removeCallbacks(tick);main.postDelayed(tick,600);
    }
    @Override protected void onPause(){active=false;main.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){
        if(sheet!=null)sheet.dismiss();
        main.removeCallbacksAndMessages(null);super.onDestroy();
    }
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!active)return;
            if(wasRunning!=SessionLog.running||prefs.getInt("mode",Options.BOTH)!=o.mode||
                    prefs.getBoolean("overlayLocked",false)!=o.lock)render(true);
            else {
                if(openSheet==RECORDS)updateLog();
                if(page==0)showWarning();
            }
            main.postDelayed(this,1000);
        }
    };
    private void navigate(int next){
        if(page==next)return;
        page=next;sampleUntil=0;render(false);
    }
    private void footer(){
        start.setText(wasRunning?"停止计时":asking?"等待授权":!access?"开启悬浮窗":!calibrated?"选择对战截图":"开始计时");
        start.setEnabled(wasRunning||!asking);
        start.setTextColor(wasRunning?CORAL:INK);
        start.setBackground(ripple(wasRunning?0xff43252d:MINT,15,0));
        String caption=wasRunning?"正在计时":!access?"未开启悬浮窗":!calibrated?"未选择对战截图":Options.STYLES[o.style];
        smallStatus.setTextColor(wasRunning?MINT:!access||!calibrated?CORAL:DIM);
        smallStatus.setText(caption+"\n"+Options.MODES[o.mode]+"  ·  "+durationText(o.duration));
    }
    private void render(boolean keepScroll){
        int y=keepScroll?scroll.getScrollY():0;
        o=new Options(prefs);
        wasRunning=SessionLog.running;
        access=Settings.canDrawOverlays(this);
        calibrated=prefs.getBoolean("calibrated",false);
        matched=!o.template.isEmpty()&&prefs.getBoolean("nameMatched",true);
        footer();
        tabs.removeAllViews();
        for(int i=0;i<titles.length;i++){
            final int j=i;
            LinearLayout item=column();item.setGravity(Gravity.CENTER);
            item.setBackground(ripple(0x00000000,10,0));
            TextView t=label(titles[i],15,page==i?MINT:DIM,page==i);
            t.setGravity(Gravity.CENTER);item.addView(t,lp(-1,36));
            View line=new View(this);line.setBackground(shape(page==i?MINT:0,2,0));
            item.addView(line,lp(26,3));item.setSelected(page==i);
            item.setContentDescription(titles[i]);item.setFocusable(true);
            item.setOnClickListener(v->navigate(j));tabs.addView(item,weight(0,-1,1));
        }
        scroll.removeAllViews();
        LinearLayout body=wide?row():column();body.setGravity(Gravity.TOP);
        body.setPadding(dp(10),dp(5),dp(10),dp(14));
        first=column();second=column();
        body.addView(first,wide?weight(0,-2,1):lp(-1,-2));
        body.addView(second,wide?weight(0,-2,1):lp(-1,-2));
        preview=null;play=null;liveWarning=null;illustratedStage=null;
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        switch(page){
            case 0:battle();break;
            case 1:appearance();break;
            case 2:recognition();break;
            case 3:about();break;
        }
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private void battle(){
        LinearLayout display=card(first,"");
        lineTitle(display,"悬浮窗预览","更换样式  ›",v->navigate(1));
        showPreview(display);
        previewControls(display,true);
        LinearLayout side=card(second,"计时对象");
        choices(side,"mode",new String[]{"看双方","只看左","只看右","自动判侧"},
                new int[]{Options.BOTH,Options.LEFT,Options.RIGHT,Options.AUTO},o.mode);
        if(o.mode==Options.AUTO){
            note(side,matched?"识别本方昵称后，仅显示对手的计时。":"自动判侧需先在对战截图中校准本方昵称。");
        }else if(o.mode==Options.BOTH)note(side,"左侧 1P，右侧 2P。两个悬浮窗可分别拖动。");
        else note(side,"可在通知栏切换「只看左」或「只看右」。");
        divider(side);
        toggle(side,"锁定悬浮窗位置","overlayLocked",o.lock);

        LinearLayout cal=card(second,"");
        lineTitle(cal,"对战截图",calibrated?"重新校准  ›":"选择截图  ›",v->openPanel(PICK_HELP));
        if(calibrated){
            TextView result=note(cal,matched?"已识别双方奥义点和本方昵称。":
                    prefs.contains("nameMatched")?"已识别双方奥义点，未识别到昵称。":"沿用上次校准结果。");
            result.setTextColor(matched?MINT:prefs.contains("nameMatched")?AMBER:DIM);
        }else note(cal,"首次使用请选择横屏对战截图。");
        liveWarning=note(cal,"");liveWarning.setTextColor(AMBER);showWarning();
        if(wasRunning)action(cal,"重新识别并清空计时",v->resetCapture());
    }
    private void showWarning(){
        if(liveWarning==null)return;
        String text=wasRunning?RecognitionNotice.help(SessionLog.warning):"";
        if(text.isEmpty()&&o.mode==Options.AUTO&&!matched&&calibrated)
            text="请重新校准昵称，或选择「看双方」。";
        if(!text.contentEquals(liveWarning.getText()))liveWarning.setText(text);
        liveWarning.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void resetCapture(){
        if(SessionLog.running){
            startService(new Intent(this,CaptureService.class).setAction(CaptureService.RESET));
            toast("正在重新识别");
        }
    }
    private void lineTitle(LinearLayout parent,String name,String action,View.OnClickListener click){
        LinearLayout line=row();
        line.addView(label(name,16,WHITE,true),weight(0,-2,1));
        TextView link=label(action,13,MINT,true);
        link.setGravity(Gravity.CENTER);link.setPadding(dp(8),0,dp(4),0);
        link.setBackground(ripple(0,9,0));link.setOnClickListener(click);
        line.addView(link,lp(-2,40));parent.addView(line,lp(-1,-2));
    }
    private void divider(LinearLayout c){
        View v=new View(this);v.setBackgroundColor(EDGE);
        LinearLayout.LayoutParams line=lp(-1,-2);line.height=1;
        addWithMargin(c,v,line,0,5);
    }
    private void previewControls(LinearLayout c,boolean home){
        LinearLayout line=row();
        TextView title=label(home?Options.STYLES[o.style]:"实战计时不变",13,DIM,true);
        line.addView(title,weight(0,-2,1));
        play=button("4 倍速试读",true);
        play.setTextSize(13);play.setOnClickListener(v->{
            if(sampleUntil>SystemClock.elapsedRealtime())sampleUntil=0;
            else {
                long now=SystemClock.elapsedRealtime();
                if(home){
                    Cooldown demo=new Cooldown();
                    demo.configure(o.duration,o.frames);
                    for(int i=0;i<o.frames;i++)demo.update(1,now-1400+i*o.interval,o.ignore,o.single);
                    for(int i=0;i<o.frames;i++)demo.update(0,now-(o.frames-i-1)*o.interval,o.ignore,o.single);
                    if(demo.remaining(now)==0)return;
                }
                sampleUntil=TimerFace.previewEnd(now,o.duration);
            }
            syncPreview();
            updateDemoLabel();
        });
        addWithMargin(line,play,lp(124,41),0,3);
        c.addView(line,lp(-1,-2));updateDemoLabel();
    }
    private final Runnable finishPreview=this::updateDemoLabel;
    private void updateDemoLabel(){
        main.removeCallbacks(finishPreview);
        if(play==null)return;
        long wait=sampleUntil-SystemClock.elapsedRealtime();
        play.setText(wait>0?"停止试读":"4 倍速试读");
        if(wait>0)main.postDelayed(finishPreview,wait+8);
    }
    private void showPreview(LinearLayout c){
        FrameLayout stage=new FrameLayout(this);
        preview=new TimerFace(this,o,true);
        preview.setAlpha(Math.min(o.lock?.79f:1f,o.opacity*.01f));
        if(page==0 && wallpaper!=null){
            illustratedStage=stage;
            stage.setBackground(new SageBackdrop(wallpaper,dp(14)));
            stage.setClipToOutline(true);
            LinearLayout strip=row();
            strip.addView(preview,weight(0,-1,64));
            strip.addView(new Space(this),weight(0,-1,36));
            stage.addView(strip,new FrameLayout.LayoutParams(-1,-1));
        }else{
            GradientDrawable gd=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xff1e4955,0xff132838,0xff252948});
            gd.setCornerRadius(dp(14));stage.setBackground(gd);
            stage.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        }
        stage.setPadding(dp(6),dp(9),dp(6),dp(9));
        addWithMargin(c,stage,lp(-1,wide?112:128),0,6);
        syncPreview();
    }
    private void syncPreview(){
        if(preview==null)return;
        int view=o.mode==Options.BOTH?2:o.mode==Options.RIGHT?1:0;
        boolean ticking=sampleUntil>SystemClock.elapsedRealtime();
        int idle=page==0?(ticking?0:1):3;
        preview.values(view,idle,view==2?2:idle,
            ticking?sampleUntil:0,ticking&&view==1?sampleUntil:0,"");
    }
    private void styleTiles(LinearLayout parent){
        LinearLayout line=null;
        for(int i=0;i<Options.STYLES.length;i++){
            if(i==0 || i==4){line=row();parent.addView(line,lp(-1,-2));}
            final int choice=i;
            boolean selected=i==o.style;
            LinearLayout tile=column();
            tile.setGravity(Gravity.CENTER);
            tile.setFocusable(true);tile.setSelected(selected);
            tile.setBackground(ripple(selected?0xff173e40:WELL,11,selected?MINT:EDGE));
            tile.setPadding(dp(4),dp(4),dp(4),dp(4));
            boolean recommended=i==Options.CLASSIC || i==Options.NUMBERS || i==Options.WOOD;
            tile.setContentDescription(Options.STYLES[i]+(recommended?"，推荐":""));
            if(recommended){
                TextView badge=label("推荐",9,AMBER,true);
                badge.setSingleLine(true);badge.setIncludeFontPadding(false);
                badge.setGravity(Gravity.CENTER);
                badge.setAutoSizeTextTypeUniformWithConfiguration(8,10,1,TypedValue.COMPLEX_UNIT_DIP);
                badge.setBackground(shape(0xff483325,7,0));
                LinearLayout.LayoutParams badgeSize=lp(28,14);
                badgeSize.gravity=Gravity.END;badgeSize.bottomMargin=dp(2);
                tile.addView(badge,badgeSize);
            }
            TimerFace face=new TimerFace(this,o,true);
            face.example(i);
            face.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(face,weight(-1,0,1));
            TextView title=label(Options.STYLES[i],12,selected?MINT:WHITE,true);
            title.setGravity(Gravity.CENTER);title.setSingleLine(true);
            title.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,TypedValue.COMPLEX_UNIT_SP);
            tile.addView(title,lp(-1,22));
            tile.setOnClickListener(v->{
                prefs.edit().putInt("style",choice).apply();
                sampleUntil=TimerFace.previewEnd(SystemClock.elapsedRealtime(),o.duration);render(true);
            });
            addWithMargin(line,tile,weight(0,i<4?86:78,1),2,3);
        }
    }
    private void appearance(){
        LinearLayout c=card(first,"计时样式");
        showPreview(c);
        previewControls(c,false);
        styleTiles(c);
        LinearLayout look=card(second,"显示设置");
        slider(look,Options.STYLES[o.style]+"大小",o.sizeKey,60,160,5,o.size,"%");
        slider(look,"不透明度","opacity",30,100,2,o.opacity,"%");
        hint(look,o.style==Options.WOOD?"木头替身 · 小数位数":"小数位数");
        choices(look,o.style==Options.WOOD?"woodPrecision":"precision",new String[]{"整数","一位小数","两位小数"},new int[]{0,1,2},o.precision);
        if(o.style==Options.WOOD)note(look,"100% 接近游戏内替身键大小。此样式的小数位数单独保存。");
        divider(look);
        toggle(look,"锁定悬浮窗位置","overlayLocked",o.lock);
        toggle(look,"只在倒计时时显示","hideIdle",o.hideIdle);
        if(o.style==Options.WOOD)toggle(look,"双侧显示 1P / 2P 标记","woodLabels",o.woodLabels);
        note(look,"锁定后可隐藏空闲窗口，不透明度上限为 79%。");
        fold(look,"位置与大小",showStyleDetails,()->showStyleDetails=!showStyleDetails);
        if(showStyleDetails){
            action(look,"恢复默认大小（100%）",v->{
                prefs.edit().putInt(o.sizeKey,100).apply();render(true);
            });
            action(look,"恢复窗口位置",v->{
                prefs.edit().remove("soloX").remove("soloY").remove("dualX").remove("dualY")
                    .remove("dualLeftX").remove("dualLeftY").remove("dualRightX").remove("dualRightY").apply();
                if(SessionLog.running)startService(new Intent(this,CaptureService.class).setAction("center"));
                toast("已恢复默认位置");
            });
        }
    }
    private void fold(LinearLayout parent,String caption,boolean expanded,Runnable change){
        divider(parent);
        lineTitle(parent,caption,expanded?"收起  −":"展开  ＋",v->{change.run();render(true);});
        View row=parent.getChildAt(parent.getChildCount()-1);
        row.setOnClickListener(v->{change.run();render(true);});
    }
    private void recognition(){
        LinearLayout perf=card(first,"识别速度");
        hint(perf,"识别分辨率");
        choices(perf,"height",new String[]{"480P","540P","720P","1080P"},new int[]{480,540,720,1080},o.height);
        hint(perf,"识别间隔");
        choices(perf,"interval",new String[]{"50 毫秒","80 毫秒","120 毫秒","200 毫秒"},new int[]{50,80,120,200},o.interval);
        note(perf,"推荐 540P、80 毫秒。设备发热时可降至 480P。");
        fold(perf,"高级设置",showAdvanced,()->showAdvanced=!showAdvanced);
        if(showAdvanced){
            hint(perf,"连续确认帧数");
            choices(perf,"frames",new String[]{"1 帧","2 帧","3 帧","4 帧"},new int[]{1,2,3,4},o.frames);
            note(perf,"默认 2 帧。1 帧响应更快，但更易误判。");
            action(perf,"恢复默认识别设置",v->{prefs.edit().putInt("height",540).putInt("interval",80).putInt("frames",2).apply();render(true);});
        }
        LinearLayout rules=card(first,"替身计时");
        slider(rules,"计时时长","duration",10000,20000,50,o.duration," 秒");
        choices(rules,"duration",new String[]{"14.85 秒","15.00 秒"},new int[]{14850,15000},o.duration);
        fold(rules,"计时规则",showRules,()->showRules=!showRules);
        if(showRules){
            toggle(rules,"忽略大招清空（4 → 0）","ignore",o.ignore);
            toggle(rules,"忽略一次减少 2 点或 3 点","single",o.single);
            note(rules,"1 → 0 正常计时。倒计时最后 0.35 秒内再减少 1 点，重新计时。新回合自动清零。");
        }
        LinearLayout pos=card(second,"奥义点和昵称");
        action(pos,calibrated?"重新校准截图":"选择对战截图",v->openPanel(PICK_HELP));
        toggle(pos,"显示识别区域","debug",o.debug);
        note(pos,"绿色表示有奥义点，浅蓝表示空格，橙色表示未识别。蓝框为昵称范围。");
        fold(pos,"重设位置和昵称",showPosition,()->showPosition=!showPosition);
        if(showPosition){
            note(pos,o.template.isEmpty()?"未设置昵称。「看双方」无需校准昵称。":"昵称已保存。");
            action(pos,"恢复默认昵称范围",v->{
                prefs.edit().remove("nameXL").remove("nameYL").remove("nameXR").remove("nameYR").remove("nameMatched").apply();render(true);
            });
            if(!o.template.isEmpty())action(pos,"清除昵称",v->{
                SharedPreferences.Editor edit=prefs.edit().remove("template").remove("nameMatched");
                if(o.mode==Options.AUTO)edit.putInt("mode",Options.BOTH);
                edit.apply();render(true);
                toast("已清除昵称");
            });
            action(pos,"恢复默认奥义点位置",v->{
                prefs.edit().remove("offsetX").remove("leftX").remove("rightX").remove("leftSpacing").remove("rightSpacing")
                     .remove("leftY").remove("rightY").remove("spacing").apply();
                toast("已恢复自动定位");render(true);
            });
        }
    }
    private void about(){
        LinearLayout identity=card(first,"");
        LinearLayout head=row();
        ImageView icon=new ImageView(this);icon.setImageResource(R.mipmap.ic_launcher);
        head.addView(icon,lp(52,52));
        LinearLayout names=column();
        names.setPadding(dp(12),dp(4),0,dp(4));
        names.addView(label(getString(R.string.app_name),18,WHITE,true));
        names.addView(label("版本 "+version+"   ·   免费开源",13,MINT,true));
        head.addView(names,weight(0,-2,1));
        addWithMargin(identity,head,lp(-1,-2),0,8);
        divider(identity);
        lineTitle(identity,"计时记录","查看记录  ›",v->openPanel(RECORDS));
        identity.getChildAt(identity.getChildCount()-1).setOnClickListener(v->openPanel(RECORDS));

        LinearLayout sharing=card(first,"开源与分享");
        note(sharing,"全部功能免费，无广告、无内购，无需登录或输入密码。");
        note(sharing,"源码已在 GitHub 公开，可按 MIT 许可修改和分享。分发时请保留版权及许可声明。");
        action(sharing,"在 GitHub 查看源码",v->openProject());
        note(sharing,"MIT 许可仅适用于代码。分发图标、背景或木头替身等图片前，请确认素材授权。");
        action(sharing,"查看 MIT 许可",v->openPanel(LICENSE));

        LinearLayout privacy=card(second,"画面与隐私");
        note(privacy,"仅从所选截图和授权共享的画面中识别奥义点、回合和昵称。不读取游戏内存，不修改游戏，不模拟操作。");
        note(privacy,"本应用无联网权限，不保存截图或录像。建议仅共享游戏窗口，使用后停止共享。");
        note(privacy,"设置、校准位置和昵称仅保存在本机。最近 120 条记录临时保留在内存中，仅在点击「复制记录」时写入剪贴板。");
        lineTitle(privacy,"校准与昵称","管理  ›",v->{showPosition=true;navigate(2);});

        LinearLayout disclaimer=card(second,"免责声明");
        note(disclaimer,"本应用由玩家独立开发，与游戏官方无关。画面遮挡或模糊可能导致误判，计时结果仅供参考。");
        note(disclaimer,"软件按现状提供，不作担保。请自行评估使用风险。免责范围以适用法律为准。");
    }
    private void licenseText(LinearLayout content){
        try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(
                getResources().openRawResource(R.raw.mit_license),java.nio.charset.StandardCharsets.UTF_8))){
            StringBuilder full=new StringBuilder();
            for(String line;(line=reader.readLine())!=null;)full.append(line).append('\n');
            TextView text=note(content,full.toString().trim());
            text.setTextIsSelectable(true);
        }catch(java.io.IOException e){note(content,"请查看源码包中的 LICENSE 文件。");}
    }
    private void openPanel(int kind){
        if(isFinishing()||isDestroyed()||sheet!=null)return;
        openSheet=kind;
        final boolean guide=kind==GUIDE,records=kind==RECORDS,license=kind==LICENSE;
        final Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar);
        sheet=dialog;
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.66f);
        LinearLayout paper=column();
        paper.setBackground(shape(SURFACE,23,EDGE));
        paper.setPadding(dp(19),dp(13),dp(19),dp(14));
        LinearLayout bar=row();
        TextView title=label(records?"计时记录":license?"MIT 开源许可":guide?"新手教程":kind==IMPORTANT?"注意事项":"选择对战截图",19,kind==IMPORTANT?CORAL:WHITE,true);
        title.setSingleLine(true);
        title.setAutoSizeTextTypeUniformWithConfiguration(12,19,1,TypedValue.COMPLEX_UNIT_SP);
        title.setCompoundDrawablesWithIntrinsicBounds(kind==IMPORTANT?0:records?R.drawable.status:guide||license?R.drawable.book:R.drawable.photo,0,0,0);
        title.setCompoundDrawablePadding(dp(9));bar.addView(title,weight(0,-2,1));
        TextView close=button("关闭",false);close.setTextSize(13);
        close.setOnClickListener(v->dialog.dismiss());bar.addView(close,lp(58,39));
        paper.addView(bar,lp(-1,46));
        ScrollView scrollPage=new ScrollView(this);
        scrollPage.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout content=column();
        scrollPage.addView(content);
        paper.addView(scrollPage,new LinearLayout.LayoutParams(-1,-2,1));
        if(records)logs(content);
        else if(license)licenseText(content);
        else if(kind==IMPORTANT)importantNotes(content);
        else instructions(content,dialog,guide);
        dialog.setContentView(paper);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d->{
            if(dialog==sheet){sheet=null;openSheet=0;statusText=null;history=null;}
        });
        dialog.show();
        int width=Math.min(dp(records||license?525:414),dp(getResources().getConfiguration().screenWidthDp)-dp(24));
        window.setLayout(Math.max(dp(230),width),WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private void openProject(){
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(PROJECT_URL))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        }catch(ActivityNotFoundException | SecurityException e){
            toast("无法打开链接，请长按网址复制");
        }
    }
    private void importantNotes(LinearLayout content){
        chapter(content,1,"截图要求",false);
        note(content,"校准必须使用真实对战或训练教官的横屏截图。");
        note(content,"不支持训练营截图。").setTextColor(CORAL);
        divider(content);
        chapter(content,2,"主动消耗奥义点",false);
        note(content,"秽土柱间等角色使用技能时也会消耗奥义点。仅凭点数变化无法区分技能和替身，可能误触发计时。");
        divider(content);
        chapter(content,3,"免费与开源",false);
        note(content,"全部功能免费，源码已公开。计时器无联网权限，画面仅在本机处理。");
        TextView url=note(content,PROJECT_URL);
        url.setTextColor(MINT);
        url.setTextIsSelectable(true);
        action(content,"打开 GitHub 项目主页  ↗",v->openProject());
        divider(content);
        TextView feedback=label("问题反馈   QQ "+FEEDBACK_QQ,15,WHITE,true);
        feedback.setTextIsSelectable(true);
        addWithMargin(content,feedback,lp(-1,-2),0,5);
        note(content,"仅收集问题，通常不单独回复。重大更新将在 GitHub 发布。");
    }
    private void instructions(LinearLayout content,Dialog dialog,boolean guide){
        if(guide){
            chapter(content,1,"开启悬浮窗权限",true);
            note(content,"在系统设置中选择「六道仙人计时器」，允许显示悬浮窗。");
            if(access)checkmark(content,"已授权");
            else action(content,"开启悬浮窗",v->{dialog.dismiss();overlayPermission();});
            divider(content);
        }
        chapter(content,guide?2:0,"选择横屏对战截图",true);
        TextView warning=note(content,"请使用真实对战或训练教官的截图。不支持训练营截图。");
        warning.setTextColor(CORAL);
        note(content,"截图需包含双方昵称和四格奥义点。核对双方亮起的数量，确认后点击「保存」。四格全暗为 0 点，可正常保存。");
        if(!guide)note(content,"截图仅用于本机校准，不上传、不另存。");
        if(calibrated&&guide)checkmark(content,"已校准奥义点位置");
        TextView select=button(calibrated?"重新选择截图":"选择游戏截图",!guide||!calibrated);
        select.setOnClickListener(v->{dialog.dismiss();pickImage();});
        addWithMargin(content,select,lp(-1,45),0,5);
        if(guide){
            divider(content);
            chapter(content,3,"开始计时",false);
            note(content,"点击「开始计时」，按提示共享游戏画面。默认显示双方计时。悬浮窗可分别拖动，锁定后仍可点击下方的游戏按键。");
            divider(content);
            hint(content,"仅显示对手计时（可选）");
            note(content,"在截图校准页选择「昵称」，指定本方位置，点击「识别昵称」。保存后在首页选择「自动判侧」。");
            note(content,"部分机型无法拖动昵称框。可轻点昵称后用方向键微调，或选择「看双方」，无需校准昵称。");
        }
    }
    private void chapter(LinearLayout c,int i,String name,boolean required){
        LinearLayout line=row();
        if(i>0){
            TextView num=label(String.valueOf(i),13,MINT,true);
            num.setGravity(Gravity.CENTER);num.setBackground(shape(0xff1a4140,14,0));
            line.addView(num,lp(26,26));
        }
        TextView caption=label(name,16,required?CORAL:WHITE,true);
        caption.setPadding(dp(i>0?8:0),0,dp(5),0);
        caption.setSingleLine(true);
        caption.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,TypedValue.COMPLEX_UNIT_SP);
        line.addView(caption,weight(0,32,1));
        if(required){
            TextView flag=label("必做",12,CORAL,true);flag.setGravity(Gravity.CENTER);
            flag.setBackground(shape(0xff48252f,7,0));
            line.addView(flag,lp(44,25));
        }
        addWithMargin(c,line,lp(-1,36),0,4);
    }
    private void checkmark(LinearLayout parent,String s){
        TextView ok=note(parent,"✓  "+s);ok.setTextColor(MINT);
    }
    private void logs(LinearLayout c){
        hint(c,"识别情况");
        statusText=label("",14,MINT,true);statusText.setLineSpacing(dp(4),1);
        c.addView(statusText);
        note(c,"单次识别耗时超过设定间隔时记为超时。此统计仅反映识别耗时，不代表游戏帧率。");
        if(wasRunning)action(c,"重新识别并清空计时",v->resetCapture());
        action(c,"复制记录",v->{
            String info=getString(R.string.app_name)+" "+version+"  /  Android "+Build.VERSION.RELEASE+"\n"
                 +Options.STYLES[o.style]+"  "+o.size+"%\n"
                 +o.height+"P  "+o.interval+"ms  "+o.frames+"帧  "+o.duration+"ms  "+Options.MODES[o.mode]
                 +"\n奥义点位置  左 "+o.leftX+" / "+o.leftY+" / "+o.leftSpacing+"%    右 "+o.rightX+" / "+o.rightY+" / "+o.rightSpacing+"%"
                 +"\n昵称偏移左 "+o.nameXL+" / "+o.nameYL+"    右 "+o.nameXR+" / "+o.nameYR+"    精度 "+o.precision
                 +"\n忽略 4→0 "+o.ignore+"  忽略减少 2 或 3 点 "+o.single+"\n"
                 +SessionLog.stats+"\n"+SessionLog.read();
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name)+"诊断",info));
            toast("已复制，不含截图和昵称");
        });
        action(c,"清空本次记录",v->{SessionLog.clear();updateLog();});
        note(c,"临时保留最近 120 条记录，停止计时后仍可复制。");
        divider(c);hint(c,"最近记录");
        history=label("",13,WHITE,false);history.setLineSpacing(dp(4),1);
        history.setTextIsSelectable(true);c.addView(history);
        updateLog();
    }
    private void updateLog(){
        if(statusText!=null){
            String help=RecognitionNotice.help(SessionLog.warning);
            statusText.setText(SessionLog.stats+(help.isEmpty()?"":"\n"+help));
        }
        if(history!=null){
            String s=SessionLog.read();
            if(!s.contentEquals(history.getText()))history.setText(s);
        }
    }

    private void startOrStop(){
        if(SessionLog.running){
            stopService(new Intent(this,CaptureService.class));
            main.postDelayed(()->render(true),250);return;
        }
        if(asking)return;
        if(!Settings.canDrawOverlays(this)){overlayPermission();return;}
        if(!prefs.getBoolean("calibrated",false)){openPanel(PICK_HELP);return;}
        if(o.mode==Options.AUTO&&o.template.isEmpty()){
            new AlertDialog.Builder(this).setTitle("请先校准昵称")
                .setMessage("自动判侧需要本方昵称。若无法调整昵称框，可选择「看双方」。")
                .setNegativeButton("校准昵称",(d,i)->openPanel(PICK_HELP))
                .setPositiveButton("看双方并继续",(d,i)->{
                    prefs.edit().putInt("mode",Options.BOTH).apply();
                    render(true);startOrStop();
                }).show();
            return;
        }
        asking=true;
        render(true);
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                &&!prefs.getBoolean("notificationAsked",false)){
            prefs.edit().putBoolean("notificationAsked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
        }else share();
    }
    private void overlayPermission(){
        try{
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVER);
            toast("请在应用列表中选择「"+getString(R.string.app_name)+"」");
        }catch(RuntimeException e){toast("请到系统设置中允许本应用显示在其他应用上层");}
    }
    private void share(){
        try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),SHARE);}
        catch(RuntimeException e){asking=false;render(true);toast("无法开启屏幕共享，请重试");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        super.onRequestPermissionsResult(code,perms,results);
        if(code==NOTIFY)share();
    }
    private void pickImage(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try{startActivityForResult(pick,PICK);}catch(ActivityNotFoundException e){toast("无法打开图片选择器，请检查系统文件管理器");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==SHARE){
            asking=false;
            if(result==RESULT_OK&&data!=null){
                try{
                    startForegroundService(new Intent(this,CaptureService.class)
                            .setAction(CaptureService.START).putExtra("permission",data));
                    toast("请切到游戏并进入横屏对战");
                }catch(RuntimeException e){toast("启动失败，请返回计时器重试");}
            }else toast("未开启画面共享");
        }else if(code==PICK && result==RESULT_OK&&data!=null&&data.getData()!=null){
            Intent adjust=new Intent(this,CalibrationActivity.class).setData(data.getData());
            adjust.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(adjust,CALIB);
        }else if(code==CALIB){
            if(result==RESULT_OK){
                toast(prefs.getBoolean("nameMatched",false)?"已保存奥义点位置和昵称":"奥义点位置已保存。未识别到昵称，仍可选择「看双方」。");
                if(page==0)scroll.scrollTo(0,0);
            }else if(result==CalibrationActivity.PICK_AGAIN)pickImage();
        }
    }

    private void toggle(LinearLayout parent,String text,String key,boolean on){
        Switch check=new Switch(this);
        check.setText(text);check.setTextColor(WHITE);check.setTextSize(14);
        check.setSwitchPadding(dp(6));
        check.setChecked(on);
        check.setOnCheckedChangeListener((button,b)->{
            prefs.edit().putBoolean(key,b).apply();
            o=new Options(prefs);
            if(preview!=null){preview.opts=o;preview.setAlpha(Math.min(o.lock?.79f:1f,o.opacity*.01f));preview.invalidate();}
        });
        check.setMinHeight(dp(48));parent.addView(check,lp(-1,-2));
    }
    private void slider(LinearLayout parent,String name,String key,int min,int max,int inc,int current,String unit){
        LinearLayout line=row();line.setMinimumHeight(dp(36));
        boolean time=key.equals("duration");
        TextView value=label((time?seconds(current):String.valueOf(current))+unit,14,MINT,true);
        line.addView(label(name,14,WHITE,true),weight(0,-2,1));line.addView(value);parent.addView(line);
        SeekBar bar=new SeekBar(this);bar.setMax((max-min)/inc);bar.setProgress((current-min)/inc);
        bar.setContentDescription(name);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){
                int x=min+inc*n;
                value.setText((time?seconds(x):String.valueOf(x))+unit);
                if(user){
                    prefs.edit().putInt(key,x).apply();o=new Options(prefs);
                    footer();
                    if(preview!=null){preview.opts=o;preview.setAlpha(Math.min(o.lock?.79f:1f,o.opacity*.01f));preview.invalidate();}
                }
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){if(time)render(true);}
        });
        parent.addView(bar,lp(-1,36));
    }
    private void choices(LinearLayout parent,String key,String[] names,int[] values,int current){
        LinearLayout r=null;
        int n=names.length>4?4:names.length;
        for(int i=0;i<names.length;i++){
            if(i%n==0){r=row();parent.addView(r,lp(-1,-2));}
            final int val=values[i];
            TextView b=button(names[i],val==current);
            b.setTextSize(13);b.setSingleLine(true);
            b.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,TypedValue.COMPLEX_UNIT_SP);
            b.setOnClickListener(v->{
                prefs.edit().putInt(key,val).apply();
                if("precision".equals(key)||"woodPrecision".equals(key))sampleUntil=TimerFace.previewEnd(SystemClock.elapsedRealtime(),o.duration);
                render(true);
            });
            addWithMargin(r,b,weight(0,40,1),2,3);
        }
        if(names.length%n!=0)for(int i=names.length%n;i<n;i++)addWithMargin(r,new View(this),weight(0,40,1),2,3);
    }
    private void hint(LinearLayout parent,String name){
        TextView v=label(name,13,DIM,false);v.setPadding(0,dp(10),0,dp(3));parent.addView(v);
    }
    private LinearLayout card(LinearLayout parent,String title){
        LinearLayout c=column();c.setPadding(dp(14),dp(14),dp(14),dp(14));
        c.setBackground(shape(0xc8111e32,19,0x597491b2));
        TextView name=label(title,16,WHITE,true);name.setPadding(0,0,0,dp(8));
        if(!title.isEmpty())c.addView(name);
        else c.setPadding(dp(14),dp(6),dp(14),dp(9));
        addWithMargin(parent,c,lp(-1,-2),5,6);return c;
    }
    private TextView note(LinearLayout c,String s){
        TextView v=label(s,13,DIM,false);v.setLineSpacing(dp(3),1);v.setPadding(0,dp(5),0,dp(4));
        c.addView(v);return v;
    }
    private void action(LinearLayout c,String name,View.OnClickListener click){
        TextView t=button(name,false);t.setOnClickListener(click);t.setMinHeight(dp(44));
        t.setPadding(dp(6),dp(7),dp(6),dp(7));addWithMargin(c,t,lp(-1,-2),0,4);
    }
    private TextView button(String s,boolean picked){
        TextView b=label(s,14,picked?MINT:WHITE,true);b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(picked?0xff173d3b:WELL,11,picked?0xff2e806e:0));
        b.setClickable(true);b.setFocusable(true);b.setSelected(picked);return b;
    }
    private TextView label(String s,float size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private GradientDrawable shape(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private Drawable ripple(int color,int radius,int stroke){
        return new RippleDrawable(ColorStateList.valueOf(0x334ffbd0),shape(color,radius,stroke),null);
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private int dp(int n){return n<=0?n:Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(dp(w),dp(h));}
    private LinearLayout.LayoutParams weight(int w,int h,int n){return new LinearLayout.LayoutParams(dp(w),dp(h),n);}
    private void addWithMargin(LinearLayout parent,View child,LinearLayout.LayoutParams par,int x,int y){
        par.setMargins(dp(x),dp(y),dp(x),dp(y));parent.addView(child,par);
    }
    private static String durationText(int n){return (n%1000==0?String.valueOf(n/1000):seconds(n))+" 秒";}
    private static String seconds(int n){return String.format(Locale.US,"%.2f",n/1000f);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
