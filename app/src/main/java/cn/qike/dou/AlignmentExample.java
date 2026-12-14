package cn.qike.dou;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Static calibration legend. No capture state, drawables or animation callbacks. */
final class AlignmentExample extends View {
    private static final int MIN_WIDTH = 104;
    private final float density;
    private final int ring;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path(), upper = new Path(), lower = new Path();
    private final Shader lit = new LinearGradient(0,-11.5f,0,11.5f,
            new int[]{0xffefffff,0xffb9faff,0xff3fdcff,0xff2186fa},
            new float[]{0,.37f,.66f,1},Shader.TileMode.CLAMP);
    private final Shader empty = new LinearGradient(0,-11.5f,0,11.5f,
            0xff0d2342,0xff27466d,Shader.TileMode.CLAMP);
    private final Shader glow = new RadialGradient(0,0,17,
            0xe019cdff,0x001170fa,Shader.TileMode.CLAMP);
    private final Shader shade = new RadialGradient(0,0,16,
            0xff061535,0xff195a70,Shader.TileMode.CLAMP);

    AlignmentExample(Context context,int ringColor){
        super(context);
        density=getResources().getDisplayMetrics().density;
        ring=ringColor;
        setContentDescription("对齐示例。四个绿圈分别对准奥义点中心，前两格亮，后两格空。");
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setStrokeJoin(Paint.Join.ROUND);
        outline.moveTo(0,-11.5f);
        outline.lineTo(8.3f,0);outline.lineTo(0,11.5f);outline.lineTo(-8.3f,0);
        outline.close();
        upper.moveTo(0,-11.5f);upper.lineTo(-8.3f,0);upper.lineTo(0,1.7f);upper.close();
        lower.moveTo(8.3f,0);lower.lineTo(0,11.5f);lower.lineTo(0,1.7f);lower.close();
    }

    /** Reserve enough width for the two live status lines before sizing the legend.
     * Only this middle section flexes. The four toolbar actions keep their widths. */
    LinearLayout beside(TextView status){
        LinearLayout row=new LinearLayout(getContext()){
            final TextPaint probe=new TextPaint(status.getPaint());

            private int needed(int sp){
                probe.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                        sp,getResources().getDisplayMetrics()));
                return (int)Math.ceil(Layout.getDesiredWidth(status.getText(),probe)+8*density);
            }

            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int width=MeasureSpec.getSize(widthSpec);
                int room=width-Math.round(MIN_WIDTH*density);
                int reserved=width;
                if(AlignmentExample.this.getVisibility()==VISIBLE && room>=needed(10)){
                    reserved=Math.min(room,Math.max(needed(15),Math.round(126*density)));
                }
                status.getLayoutParams().width=reserved;
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        row.setBaselineAligned(false);
        row.addView(status,new LinearLayout.LayoutParams(0,-1));
        row.addView(this,new LinearLayout.LayoutParams(0,-1,1));
        return row;
    }

    @Override protected void onDraw(Canvas canvas){
        float width=getWidth()/density;
        if(width<MIN_WIDTH-1 || getHeight()<=0)return;
        int save=canvas.save();
        canvas.translate(getWidth()*.5f,getHeight()*.5f);
        canvas.scale(density,density);
        String label=width<172?"示例":"对齐示例";
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(width<138?11:12);
        paint.setColor(0xffc3d5eb);
        float caption=paint.measureText(label)+9;
        float size=Math.min(1,Math.min(getHeight()/(36*density),(width-caption-6)/136));
        float start=-(caption+136*size)*.5f;
        canvas.drawText(label,start,-(paint.ascent()+paint.descent())*.5f,paint);
        canvas.translate(start+caption+17*size,0);
        canvas.scale(size,size);
        for(int i=0;i<4;i++){
            drawSlot(canvas,i<2);
            canvas.translate(34,0);
        }
        canvas.restoreToCount(save);
    }

    private void drawSlot(Canvas c,boolean bright){
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        paint.setShader(shade);
        c.drawCircle(0,0,14.7f,paint);
        if(bright){
            paint.setShader(glow);
            c.drawCircle(0,0,17,paint);
        }
        paint.setShader(bright?lit:empty);
        c.drawPath(outline,paint);
        paint.setShader(null);
        paint.setColor(bright?0x90ffffff:0x30206093);
        c.drawPath(upper,paint);
        paint.setColor(bright?0x931695fc:0x43071631);
        c.drawPath(lower,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(bright?0xff8cecff:0xff081931);
        c.drawPath(outline,paint);
        paint.setStrokeWidth(3);
        paint.setColor(0x99041423);
        c.drawCircle(0,0,14.7f,paint);
        paint.setStrokeWidth(1.85f);
        paint.setColor(ring);
        c.drawCircle(0,0,14.7f,paint);
    }
}
