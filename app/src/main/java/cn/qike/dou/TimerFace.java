package cn.qike.dou;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.os.SystemClock;

/** One renderer shared by each live window, the previews and static thumbnails. */
final class TimerFace extends View {
    private static final int[] WIDTH={100,112,112,134,79,82,123};
    private static final int[] HEIGHT={81,55,35,36,25,82,56};
    private static final float[] SCALE={.90f,.90f,.94f,.94f,1f,1f,.90f};
    private static final int SEP=12,WHITE=0xffeff5ff,ICE=0xff7aeaff,SOFT=0xffadbdcf;
    private static final Typeface MED=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private static final Typeface BOLD=Typeface.create("sans-serif",Typeface.BOLD);
    private static final Typeface COND=Typeface.create("sans-serif-condensed",Typeface.BOLD);
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final char[] digits="00.00".toCharArray();
    private final LinearGradient night=new LinearGradient(0,0,34,81,0xfa1b283f,0xf4090f1b,Shader.TileMode.CLAMP);
    private final LinearGradient glass=new LinearGradient(0,0,16,56,new int[]{0xe375bacb,0xe134738c,0xe3143c59,0xe6225876},
            new float[]{0,.18f,.7f,1},Shader.TileMode.CLAMP);
    // All five sheets are derived from the supplied reference clip. Scale once
    // through the canvas transform, with no frame decoding during a countdown.
    private static final class LogArt {
        final Bitmap ready,gray,flare,points,numbers;
        LogArt(android.content.res.Resources r){
            ready=BitmapFactory.decodeResource(r,R.drawable.log_ready);
            gray=BitmapFactory.decodeResource(r,R.drawable.log_grey);
            flare=BitmapFactory.decodeResource(r,R.drawable.log_flare);
            points=BitmapFactory.decodeResource(r,R.drawable.log_points);
            numbers=BitmapFactory.decodeResource(r,R.drawable.log_numbers);
        }
    }
    private static LogArt art;
    private final Rect src=new Rect();
    private final RectF dst=new RectF();
    private final Paint sprite=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private static final int[] CUT={0,198,250,301,372};
    private final long[] expiry=new long[2];
    private static final int FLASH=260;
    static final int PREVIEW_SPEED=4;
    private long drawNow;
    private boolean flashing;
    private void prepareWood(){
        if(art==null)art=new LogArt(getResources());
    }
    private Canvas canvas;
    Options opts;
    private int show=-1,left=-1,right=-1,thumbnail=-1;
    private long untilLeft,untilRight;
    private String waiting="等待对战";
    private final boolean preview;
    private boolean scheduled;
    private final Runnable tick=()->{scheduled=false;invalidate();};

    TimerFace(Context c,Options o,boolean preview){
        super(c);this.preview=preview;opts=o;
        if(o.style==5)prepareWood();
        setContentDescription(preview?"计时预览":"替身计时");
    }
    void example(int style){
        if(style==5)prepareWood();
        thumbnail=style;show=0;left=style==5?3:2;invalidate();
    }
    @Override protected void onDetachedFromWindow(){
        expiry[0]=expiry[1]=0;
        removeCallbacks(tick);scheduled=false;super.onDetachedFromWindow();
    }
    void values(int view,int a,int b,long aEnd,long bEnd,String msg) {
        if(show==view && left==a && right==b && untilLeft==aEnd && untilRight==bEnd && waiting.equals(msg))return;
        if(scheduled&&(untilLeft!=aEnd||untilRight!=bEnd||show!=view)){
            removeCallbacks(tick);scheduled=false;
        }
        if(opts.style==5){
            long now=SystemClock.elapsedRealtime();
            if(show!=view)expiry[0]=expiry[1]=0;
            if(view<0||aEnd>0||now<expiry[0])expiry[0]=0;
            if(view<0||bEnd>0||now<expiry[1])expiry[1]=0;
        }
        show=view;left=a;right=b;untilLeft=aEnd;untilRight=bEnd;waiting=msg;
        invalidate();
    }
    static long previewEnd(long now,int durationMs){
        // Floor to real milliseconds so the first displayed value cannot exceed the selection.
        return now+durationMs/PREVIEW_SPEED;
    }
    static int designWidth(int style,boolean two){return two?WIDTH[style]*2+SEP:WIDTH[style];}
    static int designHeight(int style){return HEIGHT[style];}
    static float overlayScale(int style,int width,int height,float density,int percent){
        float shortEdge=Math.min(width,height),longEdge=Math.max(width,height);
        float fieldHeight=Math.min(shortEdge,longEdge*9f/16f);
        // Original 1200-high HUD: the 436/620 inner sector measures ~125 pixels.
        // Use playfield geometry even when a phone changes its UI density.
        float base=style==5 ? (fieldHeight/1200f)*177f/HEIGHT[5]
                : Math.min(density,shortEdge/340f)*SCALE[style];
        return base*percent/100f;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        int s=thumbnail>=0?thumbnail:opts.style;
        float w=designWidth(s,show==2),h=HEIGHT[s];
        float scale=Math.min(getWidth()/w,getHeight()/h);
        if(preview&&thumbnail<0){
            android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
            scale=Math.min(scale,overlayScale(s,dm.widthPixels,dm.heightPixels,dm.density,opts.size));
        }
        if(scale<=0)return;
        int save=c.save();
        c.translate((getWidth()-w*scale)/2,(getHeight()-h*scale)/2);
        c.scale(scale,scale);
        canvas=c;
        long now=SystemClock.elapsedRealtime();
        // The activity supplies an already shortened deadline. Scale only the
        // displayed time and progress, keeping actual deadlines in elapsed time.
        int speed=preview&&thumbnail<0?PREVIEW_SPEED:1;
        drawNow=now;flashing=false;
        if(show<0){
            drawWaiting(s);
        }else if(thumbnail>=0){
            drawOne(s,0,2,7350);
        }else{
            if(show==0||show==2)drawOne(s,0,left,Math.max(0,untilLeft-now)*speed);
            if(show==2)c.translate(WIDTH[s]+SEP,0);
            if(show==1||show==2)drawOne(s,1,right,Math.max(0,untilRight-now)*speed);
        }
        c.restoreToCount(save);canvas=null;
        if(!scheduled && thumbnail<0 && (flashing || (show==0||show==2)&&untilLeft>now || (show==1||show==2)&&untilRight>now)){
            scheduled=true;
            long remain=show==1?untilRight-now:untilLeft-now;
            if(show==2&&untilRight>now&&(remain<=0||remain>untilRight-now))remain=untilRight-now;
            // Keep hundredths cheap. For coarser modes align updates to visible digit
            // changes. Integer mode still updates progress at least five times a second.
            int precision=s==5?opts.woodPrecision:opts.regularPrecision;
            remain*=speed;
            long delay=precision==2?Math.min(50,remain):precision==1?
                    (remain-1)%100+1:Math.min(200,(remain-1)%1000+1);
            if(flashing)delay=32;
            else {
                // Align the wood sweep with visible tenths. An 80 ms wakeup
                // followed by another at 100 ms used to draw the same digit twice.
                if(s==5&&precision!=2)delay=(remain-1)%100+1;
                else if(s==1&&precision==0)delay=(remain-1)%1000+1;
                if(speed>1)delay=Math.min(remain/speed,Math.max(16,(delay+speed-1)/speed));
            }
            postDelayed(tick,Math.max(1,delay));
        }
    }

    private void fill(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void stroke(int color,float size){p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(size);}
    private void box(float x,float y,float w,float h,float r,int color){
        fill(color);canvas.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void card(float w,float h,float r,Shader shader,int line){
        fill(0xffffffff);p.setShader(shader);
        canvas.drawRoundRect(0,0,w,h,r,r,p);
        p.setShader(null);
        stroke(line,.7f);canvas.drawRoundRect(.45f,.45f,w-.45f,h-.45f,r-.4f,r-.4f,p);
    }
    private void text(String str,float x,float y,float size,int color,Typeface face){
        if(str.isEmpty())return;
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(size);p.setTypeface(face);fill(color);
        canvas.drawText(str,x,y,p);
    }
    private void points(int n,float mid,float y,float pitch,float r,int active,int empty){
        for(int i=0;i<4;i++){
            if(i<n)fill(n==4?0xffffce59:active);else stroke(empty,1.1f);
            canvas.drawCircle(mid+(i-1.5f)*pitch,y,r,p);
        }
    }
    private void bar(float x,float y,float w,float h,float frac,int color){
        box(x,y,w,h,h*.5f,0x50829aae);
        if(frac>0)box(x,y,Math.max(h,w*frac),h,h*.5f,color);
    }
    /** Keep the same silhouette as the live timer while positioning the overlay. */
    private void drawWaiting(int s){
        float w=WIDTH[s],h=HEIGHT[s];
        boolean leftSide=waiting.startsWith("1P")||waiting.contains("左");
        boolean rightSide=waiting.startsWith("2P")||waiting.contains("右");
        if(!leftSide&&!rightSide){
            leftSide=opts.mode==Options.LEFT;
            rightSide=opts.mode==Options.RIGHT;
        }
        String label=leftSide?"1P":rightSide?"2P":"";
        int tag=leftSide?0xff79d6ff:rightSide?0xffc0aeff:ICE;
        int split=waiting.lastIndexOf('·');
        String status=split<0?waiting:waiting.substring(split+1).trim();
        if(status.equals(RecognitionNotice.LEFT)||status.equals(RecognitionNotice.RIGHT))status=RecognitionNotice.DOTS;
        int length=Math.max(1,status.length());
        int color=status.startsWith("未识别")||status.equals("画面全黑")||status.equals("没有新帧")
                ?0xffffd58a:WHITE;
        switch(s){
            case 0:
                card(w,h,14,night,0x8096aec5);
                box(5,12,2.7f,56,1.4f,tag);
                text(label,20,17,11,tag,BOLD);
                points(-1,64,13,10.3f,3.1f,ICE,0xff738196);
                text(status,52,50,Math.min(17,82f/length),color,BOLD);
                bar(13,72,75,3,0,tag);
                break;
            case 1:
                // The digits normally have no backing. Show only a fine positioning
                // outline and edge the text so a bright game scene stays legible.
                stroke(0x90c6e9ff,.8f);
                canvas.drawRoundRect(.4f,.4f,w-.4f,h-.4f,7,7,p);
                text(label,15,14,11,tag,BOLD);
                if(status.isEmpty())break;
                p.setTypeface(BOLD);p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(Math.min(20,99f/length));
                stroke(0xf509101b,2.8f);canvas.drawText(status,w/2,39,p);
                fill(color);canvas.drawText(status,w/2,39,p);
                break;
            case 2:
                card(w,h,17.5f,night,0x8096aec5);
                text(label,18,21,11,tag,BOLD);
                box(31,9,1,15,.5f,0x60a7bacd);
                text(status,69,21,Math.min(13,64f/length),color,BOLD);
                bar(18,29,76,1.7f,0,tag);
                break;
            case 3:
                card(w,h,9,night,0x7058859a);
                text(label,14,21,10,tag,BOLD);
                points(-1,46,17,10,3.3f,tag,0xff8696a9);
                text(status,98,21,Math.min(13,59f/length),color,BOLD);
                bar(9,30,116,2,0,tag);
                break;
            case 4:
                box(0,0,w,h,6,0xf20d1321);
                box(0,4,2.1f,17,1,tag);
                text(label,14,16,10,tag,BOLD);
                text(status,50,16,Math.min(11,48f/length),color,BOLD);
                break;
            case 5:
                dst.set(0,0,w,h);
                canvas.drawBitmap(art.ready,null,dst,sprite);
                fill(0x52060b17);canvas.drawCircle(37.5f,37.8f,28.8f,p);
                if(leftSide||rightSide){
                    boolean corner=opts.mode==Options.BOTH&&opts.woodLabels;
                    box(corner?0:28,corner?1:10,19,12,6,0xeb0c101a);
                    text(label,corner?9.5f:37.5f,corner?10:19,9,tag,BOLD);
                }
                if(status.isEmpty())break;
                float size=Math.min(10.5f,53f/length);
                float badge=size*length+9;
                box(38-badge/2,46,badge,15,7.5f,0xef0a101a);
                text(status,38,53.5f+size*.36f,size,color,BOLD);
                break;
            case 6:
                card(w,h,16,glass,0xc0ceffff);
                box(8,3,107,1,.5f,0x60d9ffff);
                text(label,23,24,14,tag,BOLD);
                points(-1,23,34,7.3f,2.3f,0xffb4fbff,0xff93bed0);
                box(44,12,1,26,.5f,0x80d7ffff);
                text(status,83,32,Math.min(14,66f/length),color,BOLD);
                bar(12,45,99,2.6f,0,tag);
                break;
        }
    }
    private void number(long ms,int n,float x,float y,float size,int color,boolean edge){
        p.setTypeface(COND);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(size);
        int start=0,length=1;
        if(ms<=0)digits[0]=(char)('0'+n);
        else {
            // Round up at the chosen precision. A live timer must never display zero.
            // Regular tiles keep their precision even while the wood style is selected.
            int precision=opts.regularPrecision;
            int unit=precision==2?10:precision==1?100:1000;
            int t=(int)((ms+unit-1)/unit)*(unit/10);
            digits[0]=(char)('0'+t/1000%10);digits[1]=(char)('0'+t/100%10);
            digits[3]=(char)('0'+t/10%10);digits[4]=(char)('0'+t%10);
            start=t>=1000?0:1;
            length=(precision==0?2:3+precision)-start;
        }
        if(edge){stroke(0xff0a0810,Math.max(3.1f,size*.14f));canvas.drawText(digits,start,length,x,y,p);}
        fill(color);canvas.drawText(digits,start,length,x,y,p);
    }
    private void drawOne(int s,int side,int n,long ms){
        // The draw callback may beat the next sample at the deadline.
        if(ms<=0&&n<0){drawWaiting(s);return;}
        float w=WIDTH[s], h=HEIGHT[s],mid=w*.5f;
        float frac=Math.min(1f,ms/(float)opts.duration);
        int v=ms<=0?WHITE:ms<=3000?0xffff6761:ms<=5000?0xffffa548:ms<=7000?0xffffdf4d:0xff8bfa55;
        int tag=side==0?0xff79d6ff:0xffc0aeff;
        String label=side==0?"1P":"2P";
        switch(s){
            case 0:
                card(w,h,14,night,0x8096aec5);
                box(5,12,2.7f,56,1.4f,v);
                text(label,20,17,11,tag,BOLD);
                points(n,64,13,10.3f,3.1f,ICE,0xff738196);
                number(ms,n,52,54,ms>0?34:37,v,false);
                text(ms>0?"秒":"奥义点",52,67,10,SOFT,MED);
                bar(13,72,75,3,frac,v);
                break;
            case 1:
                p.setShadowLayer(2,0,1,0xff030615);
                text(label,14,10,11,tag,BOLD);
                number(ms,n,mid,46,44,v,true);
                p.clearShadowLayer();
                if(ms<=0)text("点",mid+22,44,12,WHITE,BOLD);
                break;
            case 2:
                card(w,h,17.5f,night,0x8096aec5);
                text(label,18,21,11,tag,BOLD);
                box(31,9,1,15,.5f,0x60a7bacd);
                number(ms,n,70,24,24,v,false);
                bar(18,29,76,1.7f,frac,v);
                break;
            case 3:
                card(w,h,9,night,0x7058859a);
                text(label,14,21,10,tag,BOLD);
                points(n,46,17,10,3.3f,tag,0xff8696a9);
                number(ms,n,100,24,24,v,false);
                bar(9,30,116,2,frac,v);
                break;
            case 4:
                box(0,0,w,h,6,0xf20d1321);
                box(0,4,2.1f,17,1,tag);
                text(label,14,16,10,tag,BOLD);
                number(ms,n,50,19,19,v,false);
                break;
            case 5:
                wood(side,ms,n,frac,tag,label);
                break;
            case 6:
                card(w,h,16,glass,0xc0ceffff);
                box(8,3,107,1,.5f,0x60d9ffff);
                text(label,23,24,14,WHITE,BOLD);
                points(n,23,34,7.3f,2.3f,0xffb4fbff,0xff93bed0);
                box(44,12,1,26,.5f,0x80d7ffff);
                number(ms,n,83,35,28,ms>5000?0xffdbffff:v,false);
                bar(12,45,99,2.6f,frac,ms>5000?0xff94ffff:v);
                break;
        }
    }
    private void wood(int side,long ms,int n,float fraction,int tag,String label){
        final int save=canvas.save();
        canvas.scale(82f/620,82f/620);
        dst.set(0,0,620,620);
        canvas.drawBitmap(art.ready,null,dst,sprite);
        if(ms>0){
            if(thumbnail<0)expiry[side]=side==0?untilLeft:untilRight;
            canvas.drawBitmap(art.gray,null,dst,sprite);
            // The recovered sector starts at twelve o'clock and opens clockwise.
            fill(0xac000000);
            canvas.drawArc(65,68,501,504,-90+360*(1-fraction),360*fraction,true,p);
            woodDigits(ms);
        }else if(expiry[side]>0){
            long age=drawNow-expiry[side];
            if(age>=0&&age<FLASH){
                flashing=true;
                sprite.setAlpha(age<85?255:(int)(255*(FLASH-age)/(FLASH-85)));
                canvas.drawBitmap(art.flare,null,dst,sprite);
                sprite.setAlpha(255);
            }else expiry[side]=0;
        }
        if(n>0){
            int edge=CUT[Math.min(n,4)];
            src.set(0,241,edge,372);
            dst.set(0,241/.6f,edge/.6f,620);
            canvas.drawBitmap(art.points,src,dst,sprite);
        }
        canvas.restoreToCount(save);
        if(opts.mode==Options.BOTH&&opts.woodLabels){
            box(0,1,19,12,6,0xeb0c101a);
            text(label,9.5f,10,9,tag,BOLD);
        }
    }
    private void woodDigits(long ms){
        int precision=opts.woodPrecision;
        int unit=precision==2?10:precision==1?100:1000;
        int t=(int)((ms+unit-1)/unit)*(unit/10);
        int whole=t/100, count=(whole>=10?2:1)+precision;
        float width=112f*count+(precision>0?48:0);
        float factor=Math.min(1f,343f/width);
        float x=283-width*factor*.5f;
        int save=canvas.save();
        canvas.rotate(3,283,286);
        for(int i=0;i<count;i++){
            int place=count-i-precision-1;
            if(place==-1){
                float y=286+63*factor;
                fill(0xff050302);canvas.drawCircle(x+24*factor,y,25*factor,p);
                fill(0xffffd226);canvas.drawCircle(x+24*factor,y,16*factor,p);
                x+=48*factor;
            }
            int d=place==1?whole/10:place==0?whole%10:place==-1?t/10%10:t%10;
            int sx=(d%5)*112,sy=d/5*160;
            src.set(sx,sy,sx+112,sy+160);
            dst.set(x-14*factor,286-100*factor,x+126*factor,286+100*factor);
            canvas.drawBitmap(art.numbers,src,dst,sprite);
            x+=112*factor;
        }
        canvas.restoreToCount(save);
    }
}
