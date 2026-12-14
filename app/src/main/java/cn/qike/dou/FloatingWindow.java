package cn.qike.dou;

import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.util.DisplayMetrics;
import android.view.WindowManager.LayoutParams;

/** Main thread only. The normal window is limited to the actual timer rectangle. */
final class FloatingWindow {
    final Context context;
    final WindowManager wm;
    final SharedPreferences prefs;
    private Pane first,second;
    private Guides guides;
    private Options opts;
    private int width,height,allowedY;
    FloatingWindow(Context c) {
        Context ui=c;
        if(Build.VERSION.SDK_INT>=30){
            try{
                Display display=c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                if(display!=null)ui=c.createDisplayContext(display).createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY,null);
            }catch(RuntimeException ignored){}
        }
        context=ui;
        wm=ui.getSystemService(WindowManager.class);
        prefs=c.getSharedPreferences("dou",0);
    }
    private static int clamp(int value,int max){return Math.max(0,Math.min(max,value));}
    private LayoutParams params(int width,int height,boolean lock) {
        int flags=LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                LayoutParams.FLAG_NOT_TOUCH_MODAL | LayoutParams.FLAG_HARDWARE_ACCELERATED;
        if(lock) flags|=LayoutParams.FLAG_NOT_TOUCHABLE;
        LayoutParams l=new LayoutParams(width,height,LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        if(Build.VERSION.SDK_INT>=30) {
            l.layoutInDisplayCutoutMode=LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            l.setFitInsetsTypes(0);
        }else if(Build.VERSION.SDK_INT>=28){
            l.layoutInDisplayCutoutMode=LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        l.gravity=Gravity.LEFT|Gravity.TOP;
        return l;
    }
    void configure(Options opt) {
        remove();
        opts=opt;
        DisplayMetrics dm=new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        width=dm.widthPixels;height=dm.heightPixels;
        if(width<=height)return;
        boolean two=opt.mode==Options.BOTH;
        float scale=TimerFace.overlayScale(opt.style,width,height,dm.density,opt.size);
        int w=Math.min(two?width/3:width,Math.round(scale*TimerFace.designWidth(opt.style,false)));
        int h=Math.min(height/2,Math.round(scale*TimerFace.designHeight(opt.style)));
        float gameH=Math.min(height,width*9f/16f);
        float bandBottom=Math.max(187+Math.max(opt.leftY,opt.rightY),113+Math.max(opt.nameYL,opt.nameYR));
        allowedY=Math.min(height-h,Math.round(Math.max(height*.20f,(height-gameH)*.5f+
                gameH*bandBottom/1200f)));
        first=new Pane(two?"dualLeft":"solo",w,h,two?.23f:.5f);
        if(two)second=new Pane("dualRight",w,h,.77f);
    }
    // Each side has a real window, touch target and normalized position. Nothing
    // intercepts the space between them. Avoid stacking two locked windows.
    private final class Pane {
        final String key;
        final LayoutParams lp;
        final TimerFace face;
        boolean shown,dragging;
        int initialX,initialY;
        float startX,startY;
        Pane(String key,int w,int h,float defaultX){
            this.key=key;
            face=new TimerFace(context,opts,false);
            lp=params(w,h,opts.lock);
            lp.alpha=Math.min(opts.lock?.79f:1f,opts.opacity*.01f);
            place(Math.round((width-w)*prefs.getFloat(key+"X",defaultX)),
                  Math.round((height-h)*prefs.getFloat(key+"Y",.30f)));
            if(!opts.lock)face.setOnTouchListener((v,e)->touch(e));
        }
        void place(int x,int y){
            int w=lp.width,h=lp.height;
            x=clamp(x,width-w);
            y=Math.max(allowedY,clamp(y,height-h));
            Pane other=this==first?second:first;
            if(other!=null){
                int ox=other.lp.x,oy=other.lp.y;
                if(Math.abs(x-ox)<w && Math.abs(y-oy)<h){
                    int a=ox-w,b=ox+w,c=oy-h,d=oy+h;
                    int nx=a<0?b:b>width-w?a:x<ox?a:b;
                    int ny=c<allowedY?d:d>height-h?c:y<oy?c:d;
                    if(ny>=allowedY && ny<=height-h && Math.abs(ny-y)<Math.abs(nx-x))y=ny;
                    else x=nx;
                }
            }
            lp.x=x;lp.y=y;
        }
        private boolean touch(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    dragging=true;startX=e.getRawX();startY=e.getRawY();initialX=lp.x;initialY=lp.y;return true;
                case MotionEvent.ACTION_MOVE:
                    if(!dragging)return false;
                    place(initialX+Math.round(e.getRawX()-startX),initialY+Math.round(e.getRawY()-startY));
                    if(shown)wm.updateViewLayout(face,lp);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if(!dragging)return true;
                    dragging=false;
                    prefs.edit().putFloat(key+"X",lp.x/(float)Math.max(1,width-lp.width))
                        .putFloat(key+"Y",lp.y/(float)Math.max(1,height-lp.height)).apply();
                    return true;
                default:return true;
            }
        }
        void update(int view,int left,int right,long el,long er,String msg){
            if(opts.hideIdle && opts.lock && !opts.debug && (view<0 || (view==0?el:er)<=0)){
                hide();return;
            }
            if(view==0){right=-1;er=0;}
            if(view==1){left=-1;el=0;}
            // Keep live timers visible on a partial obstruction. Unknown counts
            // must never look like zero or reintroduce a search label mid-fight.
            if(view>=0 && (view==0?left:right)<0 && (view==0?el:er)<=0)view=-1;
            if(view>=0)msg="";
            face.values(view,left,right,el,er,msg);
            if(!shown){wm.addView(face,lp);shown=true;}
        }
        void hide(){
            if(shown){try{wm.removeViewImmediate(face);}catch(RuntimeException ignored){}shown=false;}
            dragging=false;
        }
    }
    void refresh(int side,int left,int right,long endLeft,long endRight,String waiting,boolean visible,
                 float[] x,float[] y,int a,int b){
        if(first==null)return;
        if(!visible){hide();return;}
        boolean lostL=waiting.equals(RecognitionNotice.LEFT)&&endLeft==0;
        boolean lostR=waiting.equals(RecognitionNotice.RIGHT)&&endRight==0;
        boolean both=waiting.equals(RecognitionNotice.DOTS)
                ||waiting.equals(FrameHealth.BLACK)||waiting.equals(FrameHealth.STALLED);
        if(second==null){
            boolean active=side==0?endLeft>0:side==1&&endRight>0;
            first.update(!active&&(both||lostL||lostR)?-1:side,left,right,endLeft,endRight,waiting);
        }
        else {
            boolean search=FrameHealth.SEARCH.equals(waiting);
            first.update(both&&endLeft==0||lostL?-1:0,left,-1,endLeft,0,lostL?RecognitionNotice.LEFT:
                    search?"1P · "+FrameHealth.SEARCH:both?"1P · "+waiting:"1P · "+RecognitionNotice.PENDING);
            second.update(both&&endRight==0||lostR?-1:1,-1,right,0,endRight,lostR?RecognitionNotice.RIGHT:
                    search?"2P · "+FrameHealth.SEARCH:both?"2P · "+waiting:"2P · "+RecognitionNotice.PENDING);
        }
        if(opts.debug && x!=null){
            if(guides==null){
                guides=new Guides(context);
                LayoutParams l=params(width,allowedY,true);
                l.alpha=.74f;
                wm.addView(guides,l);
            }
            guides.set(x,y,a,b);
        }
    }
    void hide(){
        if(guides!=null){try{wm.removeViewImmediate(guides);}catch(RuntimeException ignored){}guides=null;}
        if(first!=null)first.hide();
        if(second!=null)second.hide();
    }
    void remove(){hide();first=second=null;}

    private final class Guides extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[] xx=new float[8],yy=new float[8];
        int left=-2,right=-2;
        Guides(Context c){super(c);}
        void set(float[] x,float[] y,int a,int b){
            boolean change=left!=a||right!=b;
            left=a;right=b;
            for(int i=0;i<8;i++){
                change|=Math.abs(xx[i]-x[i])>.0009f||Math.abs(yy[i]-y[i])>.001f;
                xx[i]=x[i];yy[i]=y[i];
            }
            if(change)invalidate();
        }
        @Override protected void onDraw(Canvas c){
            float s=Math.min(height,width*9f/16f)/1200f;
            float top=height*.5f-600*s;
            // Put the guide outside the sampled strip to avoid capturing our own strokes.
            p.setStyle(Paint.Style.FILL);p.setColor(0xff75cfff);
            for(int side=0;side<2;side++){
                float cx=width*.5f+((side==0?-580:580)+(side==0?opts.nameXL:opts.nameXR))*s;
                float cy=top+(65+(side==0?opts.nameYL:opts.nameYR))*s;
                for(int dx=-1;dx<=1;dx+=2)for(int dy=-1;dy<=1;dy+=2){
                    float x=cx+dx*505*s,y=cy+dy*43*s;
                    float l=x-dx*19*s,b=y-dy*14*s;
                    c.drawRoundRect(Math.min(x,l),y-1.5f*s,Math.max(x,l),y+1.5f*s,s,s,p);
                    c.drawRoundRect(x-1.5f*s,Math.min(y,b),x+1.5f*s,Math.max(y,b),s,s,p);
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f,s*3));
            for(int i=0;i<8;i++){
                int count=i<4?left:right;
                p.setColor(count<0?0xffffa85d:i%4<count?0xff35ff8b:0xffd4f9ff);
                float x=xx[i]*width, y=yy[i]*height;
                // Keep guide marks off the center and rim probes, even when the overlay is captured.
                float r=20*s;
                c.drawArc(x-r,y-r,x+r,y+r,55,70,false,p);
                c.drawArc(x-r,y-r,x+r,y+r,235,70,false,p);
            }
        }
    }
}
