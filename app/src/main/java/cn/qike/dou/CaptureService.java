package cn.qike.dou;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;
import java.nio.ByteBuffer;

/** Foreground service with a single, consent-bound virtual display per session. */
public final class CaptureService extends Service implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String START="begin", RESET="reset", STOP="stop", LEFT="left", RIGHT="right";
    private static final String CHANNEL="screen";
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler work;
    private SharedPreferences prefs;
    private FloatingWindow window;
    private MediaProjection projection;
    private volatile boolean closing,visible=true;
    private volatile int generation;
    private int contentWidth,contentHeight,dpi;
    private Options options;
    private static final String LOCK="toggleLock",REFRESH="refresh";
    private volatile int temporarySide=-1;
    private void updateNotice(){
        if(closing||projection==null)return;
        try{getSystemService(NotificationManager.class).notify(193,notification());}
        catch(SecurityException ignored){}
    }
    private void clearTemporary(){
        if(temporarySide>=0){
            temporarySide=-1;
            main.post(this::updateNotice);
        }
    }

    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("dou",0);
        window=new FloatingWindow(this);
        options=new Options(prefs);
        thread=new HandlerThread("FourBeans-Sampler",android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        work=new Handler(thread.getLooper());
        NotificationChannel channel=new NotificationChannel(CHANNEL,"对战计时",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
    private PendingIntent action(String name,int code){
        return PendingIntent.getService(this,code,new Intent(this,CaptureService.class).setAction(name),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(){
        android.graphics.drawable.Icon icon=android.graphics.drawable.Icon.createWithResource(this,R.drawable.status);
        Intent back=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.status)
                .setContentTitle(getString(R.string.app_name)+"  ·  "+(temporarySide>=0?"本回合"+Options.MODES[temporarySide+1]:Options.MODES[options.mode]))
                .setContentText("正在识别游戏画面，点击打开设置")
                .setContentIntent(PendingIntent.getActivity(this,1,back,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE);
        if(options.mode==Options.BOTH){
            b.addAction(new Notification.Action.Builder(icon,options.lock?"解锁拖动":"锁定位置",action(LOCK,5)).build());
            b.addAction(new Notification.Action.Builder(icon,"重新识别",action(REFRESH,6)).build());
        }else{
            b.addAction(new Notification.Action.Builder(icon,"只看左",action(LEFT,2)).build());
            b.addAction(new Notification.Action.Builder(icon,"只看右",action(RIGHT,3)).build());
        }
        return b.addAction(new Notification.Action.Builder(icon,"停止",action(STOP,4)).build()).build();
    }

    @Override public int onStartCommand(Intent in,int flags,int id) {
        String a=in==null?null:in.getAction();
        if(STOP.equals(a)||a==null){stopSelf();return START_NOT_STICKY;}
        if(!START.equals(a)){
            if(projection==null){stopSelf();return START_NOT_STICKY;}
            if(LOCK.equals(a))prefs.edit().putBoolean("overlayLocked",!prefs.getBoolean("overlayLocked",false)).apply();
            if(RESET.equals(a)||REFRESH.equals(a)){
                SessionLog.note("手动重新识别");
                checkPhysicalOrientation();
                applyOptions(true,true,false);
            }
            if("center".equals(a))applyOptions(false);
            if(LEFT.equals(a)||RIGHT.equals(a)){
                int chosen=LEFT.equals(a)?0:1;
                if(options.mode==Options.AUTO){
                    temporarySide=chosen;
                    updateNotice();
                    SessionLog.note(chosen==0?"本回合手动看左":"本回合手动看右");
                }else prefs.edit().putInt("mode",chosen+1).apply();
            }
            return START_NOT_STICKY;
        }
        if(projection!=null || closing)return START_NOT_STICKY;
        try {
            if(Build.VERSION.SDK_INT>=29) {
                startForeground(193,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            }else startForeground(193,notification());
            if(!Settings.canDrawOverlays(this))throw new SecurityException("overlay");
            Intent data=in.getParcelableExtra("permission");
            if(data==null)throw new SecurityException("permission");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,data);
            if(projection==null)throw new SecurityException("projection");
            projection.registerCallback(callback,main);
            SessionLog.begin();
            prefs.registerOnSharedPreferenceChangeListener(this);
            physicalSize();
            applyOptions(true);
            scheduleOrientationCheck();
        }catch(RuntimeException e){fail("启动失败，请检查悬浮窗和录屏授权",e);}
        return START_NOT_STICKY;
    }
    private void physicalSize(){
        DisplayMetrics dm=new DisplayMetrics();
        window.wm.getDefaultDisplay().getRealMetrics(dm);
        contentWidth=dm.widthPixels;contentHeight=dm.heightPixels;dpi=dm.densityDpi;
    }

    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){if(!closing)stopSelf();}
        @Override public void onCapturedContentResize(int w,int h){
            if(closing||w<=0||h<=0||(w==contentWidth&&h==contentHeight))return;
            contentWidth=w;contentHeight=h;
            applyOptions(true);
            scheduleOrientationCheck();
        }
        @Override public void onCapturedContentVisibilityChanged(boolean shown){
            if(closing||shown==visible)return;
            visible=shown;
            SessionLog.note(shown?"共享画面可见":"共享画面暂不可见");
            if(!shown){
                window.hide();
                work.post(()->{
                    wasVisible=false;
                    SessionLog.stats="共享画面暂不可见"+(lastLandscape.isEmpty()?"":"\n上次横屏\n"+lastLandscape);
                });
            }else {
                applyOptions(false);
                scheduleOrientationCheck();
            }
        }
    };

    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(projection==null||closing)return;
        if(Build.VERSION.SDK_INT<34)physicalSize();
        applyOptions(false);
        scheduleOrientationCheck();
    }
    private boolean checkPhysicalOrientation(){
        DisplayMetrics dm=new DisplayMetrics();
        window.wm.getDefaultDisplay().getRealMetrics(dm);
        if(dm.widthPixels<=dm.heightPixels || contentWidth>contentHeight)return false;
        physicalSize();
        SessionLog.note("横屏尺寸未同步，重新匹配屏幕");
        return true;
    }
    private void scheduleOrientationCheck(){
        main.removeCallbacks(checkRotation);
        main.postDelayed(checkRotation,1200);
    }
    private final Runnable checkRotation=()->{
        if(!closing&&projection!=null&&visible&&checkPhysicalOrientation())applyOptions(true);
    };
    private final Runnable reload=()->applyOptions(false);
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
        if(key!=null&&(key.startsWith("solo")||key.startsWith("dual")))return;
        main.removeCallbacks(reload);
        main.postDelayed(reload,100);
    }
    private void applyOptions(boolean force){
        if(closing||projection==null)return;
        applyOptions(force,false,false);
    }
    private void applyOptions(boolean force,boolean reattach,boolean autoRetry){
        if(closing||projection==null)return;
        final Options previous=options;
        final Options o=options=new Options(prefs);
        final int w=contentWidth,h=contentHeight,g=++generation, density=dpi;
        final MediaProjection session=projection;
        if(previous.mode!=o.mode||force){temporarySide=-1;updateNotice();}
        else if(previous.lock!=o.lock)updateNotice();
        if(!autoRetry)window.configure(o);
        work.post(()->{
            if(closing||g!=generation)return;
            try{
                boolean reset=force||o.needsReset(config);
                boolean sideReset=reset||o.mode!=config.mode||o.nameChanged(config);
                config=o;activeGen=g;
                for(Cooldown timer:timers)timer.configure(o.duration,o.frames);
                if(sideReset){names=new NameReader(o.template,o.nameXL,o.nameYL,o.nameXR,o.nameYR);side.clear();selected=-2;}
                int shortEdge=Math.max(1,Math.min(w,h));
                float factor=Math.min(1f,(w>h?o.height:320)/(float)shortEdge);
                int iw=Math.max(2,Math.round(w*factor*.5f)*2);
                int ih=Math.max(2,Math.round(h*factor*.5f)*2);
                if(reattach||images==null||iw!=imageW||ih!=imageH){
                    // Reconnecting the same surface after a black or stalled frame
                    // must not cancel either timer or clear the last confirmed side.
                    if(!autoRetry||images==null||iw!=imageW||ih!=imageH)reset=true;
                    if(display!=null)display.setSurface(null);
                    if(images!=null)images.close();
                    imageW=iw;imageH=ih;
                    images=ImageReader.newInstance(iw,ih,PixelFormat.RGBA_8888,2);
                    if(display==null) {
                        display=session.createVirtualDisplay("FourBeans",iw,ih,density,
                                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,images.getSurface(),null,work);
                        if(display==null)throw new IllegalStateException("no display");
                    }else{
                        display.resize(iw,ih,density);
                        display.setSurface(images.getSurface());
                    }
                    SessionLog.note("采集尺寸 "+iw+" × "+ih);
                }
                if(reset){
                    for(Cooldown timer:timers)timer.reset();
                    dots.reset();
                    rounds.clear();clockDue=0;
                    side.clear();selected=-2;
                    lastHud=lastFrame=0;
                    started=SystemClock.elapsedRealtime();
                    statsStart=started;frames=0;cost=0;errors=0;
                    health.reset(started,autoRetry);
                    diagnostic="";
                    if(iw<=ih)SessionLog.stats="等待游戏切换至横屏"+(lastLandscape.isEmpty()?"":"\n上次横屏\n"+lastLandscape);
                    else SessionLog.stats="等待横屏画面";
                }else if(autoRetry||!wasVisible&&visible){
                    health.reset(SystemClock.elapsedRealtime(),autoRetry);
                    statsStart=SystemClock.elapsedRealtime();
                    cost=frames=0;
                }
                wasVisible=visible;
                if(!visible){
                    SessionLog.stats="共享画面暂不可见";
                }
                if(reset||sideReset){
                    if(autoRetry)notice.newRound();else notice.reset();
                    SessionLog.warning="";
                }
                pushed=false;
                SessionLog.note(Options.MODES[o.mode]+" · "+o.interval+" ms · "+o.frames+" 帧确认");
                work.removeCallbacks(poll);
                work.post(poll);
            }catch(RuntimeException e){main.post(()->fail("无法读取画面，请重新共享",e));}
        });
    }

    // Capture thread only. No bitmap conversion, JPEG encoding, frame history or disk IO.
    private VirtualDisplay display;
    private ImageReader images;
    private Options config;
    private final DotReader dots=new DotReader();
    private final Cooldown[] timers={new Cooldown(),new Cooldown()};
    private final SideLock side=new SideLock();
    private final RoundReader rounds=new RoundReader();
    private long clockDue;
    private NameReader names;
    private int selected=-2,activeGen, imageW,imageH,frames,errors;
    private long started,lastFrame,lastHud,statsStart,cost;
    private long totalSamples,overBudget,peakNanos;
    private final FrameHealth health=new FrameHealth();
    private final RecognitionNotice notice=new RecognitionNotice();
    private String lastLandscape="",diagnostic="";
    private boolean wasVisible,pausedForCalibration;
    private void readHealth(long now,boolean frame,boolean black,boolean hasHud){
        boolean retry=health.check(now,frame,black,hasHud);
        String label=hasHud?"":health.state;
        if(!label.equals(diagnostic) && (hasHud || now-Math.max(started,lastHud)>2100)){
            if(!hasHud)SessionLog.note(label.equals(FrameHealth.SEARCH)?"画面正常，正在定位奥义点":label);
            else if(!diagnostic.isEmpty())SessionLog.note("已重新识别奥义点");
            diagnostic=label;
        }
        if(retry){
            final int gen=activeGen;
            final String reason=health.state;
            main.post(()->{
                if(closing||projection==null||!visible||generation!=gen)return;
                SessionLog.note(reason+"，自动重新识别");
                checkPhysicalOrientation();
                applyOptions(false,true,true);
            });
        }
    }
    private final Runnable poll=new Runnable(){
        @Override public void run(){
            if(closing||images==null)return;
            long now=SystemClock.elapsedRealtime();
            boolean editing=SessionLog.calibrating;
            if(editing!=pausedForCalibration){
                pausedForCalibration=editing;
                notice.reset();SessionLog.warning="";
                pushed=false;
                if(editing){
                    main.post(()->{if(!closing&&SessionLog.calibrating)window.hide();});
                }else{
                    health.reset(now,false);
                    statsStart=now;
                    cost=frames=0;
                }
            }
            boolean game=imageW>imageH&&visible&&!editing;
            long sampleStart=game?SystemClock.elapsedRealtimeNanos():0;
            boolean sampled=false;
            try(Image im=images.acquireLatestImage()){
                if(im!=null&&game){
                    Image.Plane plane=im.getPlanes()[0];
                    ByteBuffer buf=plane.getBuffer();
                    int row=plane.getRowStride(),px=plane.getPixelStride();
                    dots.read(buf,imageW,imageH,row,px,config.leftX,config.leftY,config.leftSpacing,
                            config.rightX,config.rightY,config.rightSpacing);
                    boolean hasHud=dots.count[0]>=0||dots.count[1]>=0;
                    readHealth(now,true,!hasHud && FrameHealth.isBlack(buf,imageW,imageH,row,px),hasHud);
                    // A new round's clock can appear before the diamonds return.
                    if(now>=clockDue && (hasHud || lastHud>0&&RoundReader.watch(now,lastHud,config.interval,timers[0],timers[1]))){
                        clockDue=now+200;
                        if(rounds.started(buf,imageW,imageH,row,px,now)){
                            notice.newRound();SessionLog.warning="";
                            for(Cooldown timer:timers)timer.reset();
                            side.clear();
                            clearTemporary();
                            selected=-2;
                            SessionLog.note("新回合  ·  计时归零，重新判侧");
                        }
                    }
                    if(lastHud>0 && now-lastHud>=1800)clearTemporary();
                    if(config.mode==Options.AUTO&&side.due(now,hasHud))
                        side.observe(now,names.identify(buf,imageW,imageH,row,px));
                    lastFrame=now;
                    if(hasHud)lastHud=now;
                    consume(now,dots.count[0],dots.count[1]);
                    sampled=true;
                }else if(game&&(lastFrame==0||now-lastFrame>700)){
                    readHealth(now,false,false,false);
                    side.due(now,false);
                    consume(now,-1,-1);
                }
                errors=0;
            }catch(RuntimeException e){
                if(++errors>=4){main.post(()->fail("画面中断，请重新共享",e));return;}
            }
            if(sampled){
                long nanos=SystemClock.elapsedRealtimeNanos()-sampleStart;
                peakNanos=Math.max(peakNanos,nanos);
                if(nanos>config.interval*1000000L)overBudget++;
                totalSamples++;
                frames++;
                cost+=nanos;
            }
            if(game&&now-statsStart>=2000){
                long rate=Math.round(frames*10000.0/(now-statsStart));
                SessionLog.stats=imageW+" × "+imageH+"   ·   "+rate/10+"."+rate%10+" 次识别/秒\n左 "+count(0)
                        +" 点    右 "+count(1)+" 点   ·   "+(selected<0?"正在判侧":selected==0?"看左":selected==1?"看右":"看双方")
                        +"\n平均识别耗时 "+(frames==0?"—":millis(cost/frames))+" ms/次"
                        +(config.mode==0?"   ·   昵称相似度 "+names.scores[0]+" / "+names.scores[1]:"")
                        +"\n"+samplingSummary();
                if(!diagnostic.isEmpty())SessionLog.stats+="\n"+diagnostic;
                lastLandscape=SessionLog.stats;
                statsStart=now;frames=0;cost=0;
            }
            int wait=game?config.interval:320;
            if(!closing)work.postDelayed(this,Math.max(16,wait-(SystemClock.elapsedRealtime()-now)));
        }
    };
    private static String millis(long nanos){
        long t=(nanos+5000)/10000;
        return t/100+"."+(t%100<10?"0":"")+t%100;
    }
    private String samplingSummary(){
        return "最长耗时 "+millis(peakNanos)+" ms  ·  超时 "+overBudget+" / "+totalSamples+" 次";
    }
    private String count(int n){return timers[n].count()<0?"—":String.valueOf(timers[n].count());}
    private boolean pushed,lastVisible;
    private int prevL,prevR,prevSide;
    private long prevEL,prevER,debugTime;
    private String prevWait;
    private void consume(long now,int l,int r){
        for(int i=0;i<2;i++){
            Cooldown t=timers[i];String old=t.event();
            t.update(i==0?l:r,now,config.ignore,config.single,(i==0?r:l)>=0);
            if(old!=t.event())SessionLog.note((i==0?"左  ":"右  ")+t.event());
        }
        int forced=temporarySide;
        int next=config.mode==0?(forced>=0?forced:side.enemy()):config.mode-1;
        if(next!=selected){
            selected=next;
            SessionLog.note(next<0?"等待昵称确认":next==0?"显示左侧":next==1?"显示右侧":"显示双方");
        }
        final boolean show=visible;
        long rl=timers[0].remaining(now),rr=timers[1].remaining(now);
        String problem=notice.check(now,l,r,next,side.pendingEnemy(),rl>0,rr>0);
        if(FrameHealth.BLACK.equals(diagnostic)||FrameHealth.STALLED.equals(diagnostic))problem="";
        if(!problem.equals(SessionLog.warning)){
            SessionLog.warning=problem;
            if(!problem.isEmpty())SessionLog.note(RecognitionNotice.help(problem));
        }
        final int which=notice.displaySide();
        final int left=timers[0].count(),right=timers[1].count();
        final String msg=notice.overlay(problem,left>=0||right>=0,diagnostic);
        final long el=rl==0?0:rl+now,er=rr==0?0:rr+now;
        boolean guides=config.debug&&now-debugTime>=240;
        if(pushed&&!guides&&prevL==left&&prevR==right&&prevSide==which&&prevEL==el
                &&prevER==er&&lastVisible==show&&prevWait==msg)return;
        pushed=true;
        prevL=left;prevR=right;prevSide=which;prevEL=el;prevER=er;lastVisible=show;prevWait=msg;
        final int g=activeGen;
        final float[] x=config.debug?new float[8]:null, y=config.debug?new float[8]:null;
        if(x!=null){
            debugTime=now;
            for(int i=0;i<8;i++){x[i]=dots.x[i]/imageW;y[i]=dots.y[i]/imageH;}
        }
        main.post(()->{
            if(closing||g!=generation||!visible||SessionLog.calibrating)return;
            try{window.refresh(which,left,right,el,er,msg,show,x,y,l,r);}
            catch(RuntimeException e){fail("无法显示悬浮窗，请检查权限",e);}
        });
    }

    private void fail(String message,Exception e){
        if(closing)return;
        SessionLog.note(message+" · "+e.getClass().getSimpleName());
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
        stopSelf();
    }
    @Override public void onDestroy(){
        closing=true;
        SessionLog.running=false;
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        main.removeCallbacks(reload);
        main.removeCallbacks(checkRotation);
        window.remove();
        work.removeCallbacksAndMessages(null);
        final MediaProjection old=projection;
        projection=null;
        if(old!=null)old.unregisterCallback(callback);
        work.post(()->{
            if(totalSamples>0)SessionLog.note("取帧和识别  "+samplingSummary());
            try{if(display!=null)display.release();}catch(RuntimeException ignored){}
            try{if(images!=null)images.close();}catch(RuntimeException ignored){}
            try{if(old!=null)old.stop();}catch(RuntimeException ignored){}
            thread.quitSafely();
        });
        stopForeground(STOP_FOREGROUND_REMOVE);
        SessionLog.note("采集已停止");
        super.onDestroy();
    }
}
