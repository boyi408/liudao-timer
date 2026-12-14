package cn.qike.dou;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Static artwork for the settings activity. Both crops share the same pixels. */
final class SageBackdrop extends Drawable {
    private final Bitmap image;
    private final int radius;
    private final Paint bitmapPaint=new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shade=new Paint();
    private final RectF target=new RectF();

    static Bitmap load(Resources resources){
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inScaled=false;
        opts.inPreferredConfig=Bitmap.Config.RGB_565;
        try{return BitmapFactory.decodeResource(resources,R.drawable.sage_background,opts);}
        catch(Resources.NotFoundException | OutOfMemoryError ignored){return null;}
    }

    SageBackdrop(Bitmap image,int radius){
        this.image=image;
        this.radius=radius;
        if(radius==0)shade.setColor(0x60070e1c);
    }

    @Override protected void onBoundsChange(Rect b){
        if(b.isEmpty())return;
        float w=b.width(), h=b.height();
        float aspect=(float)image.getWidth()/image.getHeight();
        if(radius==0){
            float width=Math.max(w,h*aspect), height=width/aspect;
            float x=b.left+(w-width)*.5f, y=b.top+(h-height)*.3f;
            target.set(x,y,x+width,y+height);
        }else{
            // Keep the eyes on the right and fade to a solid field behind the timers.
            float width=Math.max(w*.52f,Math.max(h*aspect/.56f,Math.min(w,h*2.15f)));
            float height=width/aspect;
            float x=b.left+w*.805f-width*.54f, y=b.top+h*.535f-height*.305f;
            target.set(x,y,x+width,y+height);
            shade.setShader(new LinearGradient(b.left,0,b.right,0,
                    new int[]{0xff162a43,0xff101b32,0x900c1529,0x000c1529},
                    new float[]{0,Math.max(.5f,(x-b.left)/w),.66f,.765f},Shader.TileMode.CLAMP));
        }
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();
        if(b.isEmpty())return;
        int saved=c.save();
        c.clipRect(b);
        c.drawBitmap(image,null,target,bitmapPaint);
        c.drawRect(b,shade);
        c.restoreToCount(saved);
    }
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),radius);}
    @Override public void setAlpha(int value){bitmapPaint.setAlpha(value);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){bitmapPaint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
