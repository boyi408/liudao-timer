package cn.qike.dou;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Local still-image calibration. The selected file is only opened for reading. */
public final class CalibrationActivity extends Activity {
    static final int PICK_AGAIN = RESULT_FIRST_USER;
    static final int BG = 0xff0b111c, PANEL = 0xff121e2e, SURFACE = 0xff203048;
    static final int TEXT = 0xfff4f8ff, SUB = 0xffafc0d8, MINT = 0xff60e5c0;
    static final int WARN = 0xffffbe72;
    private static final int ALIGNED = 0xff50e98c;
    private static final String[] KEYS = {"leftX","leftY","leftSpacing","rightX","rightY","rightSpacing",
            "nameXL","nameYL","nameXR","nameYR"};
    private static final int[] DEFAULT = {0,0,100,0,0,100,0,0,0,0};
    private final int[] values = DEFAULT.clone();
    private final TextView[] labels = new TextView[5];
    private final DotReader reader = new DotReader();
    private final RectF glyph = new RectF();
    private NameReader names;
    private SharedPreferences prefs;
    private Bitmap image;
    private ByteBuffer pixels;
    private int w,h,mySide=-1,length=6,editSide,matched=-1;
    private float scale,top;
    private Preview preview;
    private AlignmentExample example;
    private TextView left,right,dotsTab,nameTab,nameHint,save,learn,status;
    private TextView rangeButton,boxButton,dotLeft,dotRight;
    private LinearLayout dotsPanel,namePanel,rangeTools,boxTools;
    private ScrollView controls;
    private boolean showName,boxMode,boxChanged;
    private String pending="",nameError="";
    private int rowHeight;
    private TextView undo;
    private Runnable revert;
    private void checkpoint(){
        final int[] pos=values.clone();
        final RectF r=new RectF(glyph);
        final boolean withName=showName,manual=boxMode,changed=boxChanged;
        final int edited=editSide,owner=mySide,chars=length;
        final String mask=pending,previousError=nameError;
        revert=()->{
            System.arraycopy(pos,0,values,0,pos.length);
            glyph.set(r);showName=withName;boxMode=manual;boxChanged=changed;
            editSide=edited;mySide=owner;length=chars;pending=mask;nameError=previousError;
            reader.reset();readNames();refresh();
        };
        undo.setEnabled(true);undo.setAlpha(1f);
    }
    private void undoEdit(){
        Runnable change=revert;
        revert=null;
        if(change!=null)change.run();
        undo.setEnabled(false);undo.setAlpha(.4f);
    }
    private volatile boolean closed;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("dou",MODE_PRIVATE);
        Options opt=new Options(prefs);
        int[] saved={opt.leftX,opt.leftY,opt.leftSpacing,opt.rightX,opt.rightY,opt.rightSpacing,
                opt.nameXL,opt.nameYL,opt.nameXR,opt.nameYR};
        for(int i=0;i<values.length;i++)values[i]=state==null?saved[i]:state.getInt(KEYS[i],saved[i]);
        if(state!=null){
            mySide=state.getInt("side",-1);
            editSide=state.getInt("editSide",0);
            length=state.getInt("chars",6);
            pending=state.getString("pending","");
            nameError=state.getString("nameError","");
            showName=state.getBoolean("showName");
            boxMode=state.getBoolean("boxMode");
            boxChanged=state.getBoolean("boxChanged");
            RectF prior=state.getParcelable("box");
            if(prior!=null)glyph.set(prior);
        }
        createLayout();
        refresh();
        Uri uri=getIntent().getData();
        if(uri==null||!"content".equals(uri.getScheme())){
            failed();
            return;
        }
        new Thread(()->decode(uri),"calibration").start();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        for(int i=0;i<values.length;i++)out.putInt(KEYS[i],values[i]);
        out.putInt("side",mySide);
        out.putInt("editSide",editSide);
        out.putInt("chars",length);
        out.putString("pending",pending);
        out.putString("nameError",nameError);
        out.putBoolean("showName",showName);
        out.putBoolean("boxMode",boxMode);
        out.putBoolean("boxChanged",boxChanged);
        out.putParcelable("box",new RectF(glyph));
    }

    @Override protected void onStart(){
        super.onStart();
        SessionLog.calibrating=true;
    }
    @Override protected void onStop(){
        SessionLog.calibrating=false;
        super.onStop();
    }
    @Override protected void onDestroy() {
        closed = true;
        super.onDestroy();
    }

    private void decode(Uri uri) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, options);
            }
            int longest = options.outWidth;
            if (longest <= options.outHeight || options.outHeight < 140 ||
                    longest > 65536 || closed) throw new IOException();
            options.inJustDecodeBounds = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            options.inSampleSize = 1;
            while (longest > 1800 * options.inSampleSize) options.inSampleSize *= 2;
            Bitmap bitmap;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            if (bitmap == null || bitmap.getWidth() > 1800 ||
                    bitmap.getHeight() < 140) throw new IOException();
            int width = bitmap.getWidth(), height = bitmap.getHeight();
            int[] row = new int[width];
            ByteBuffer rgba = ByteBuffer.allocate(width * height * 4);
            for (int y = 0; y < height; y++) {
                if (closed) return;
                bitmap.getPixels(row, 0, width, 0, y, width, 1);
                // getPixels uses ARGB ints. putInt is big-endian by default.
                for (int argb : row) rgba.putInt((argb << 8) | (argb >>> 24));
            }
            rgba.rewind();
            runOnUiThread(()->{
                if(closed||isFinishing())return;
                pixels=rgba;
                image=bitmap;
                w=width;h=height;
                scale=Math.min(h,w*(9f/16f))/1200f;
                top=h*.5f-600*scale;
                readNames();
                if(mySide==-1)mySide=matched;
                readDots();
                if(reader.count[0]>=0&&reader.count[1]<0)editSide=1;
                if(boxMode && glyph.isEmpty())startBox();
                refresh();
            });
        } catch(IOException | RuntimeException | OutOfMemoryError e){
            runOnUiThread(this::failed);
        }
    }

    private void failed() {
        if (closed || isFinishing()) return;
        Toast.makeText(this, "请选择对战或训练教官的横屏截图。训练营截图不可用。", Toast.LENGTH_LONG).show();
        finish();
    }

    private NameReader matcher(String s) {
        return new NameReader(s,values[6],values[7],values[8],values[9]);
    }
    private void readNames(){
        if(pixels==null)return;
        names=matcher(pending.isEmpty()?prefs.getString("template",""):pending);
        matched=names.identify(pixels,w,h,w*4,4);
    }
    private boolean dotsReady(){
        return pixels!=null&&reader.count[0]>=0&&reader.count[1]>=0;
    }
    private String missingDots(){
        return (reader.count[0]<0?(reader.count[1]<0?"两侧":"左侧"):"右侧")+"奥义点未识别";
    }
    private boolean otherSide(){
        return matched>=0 && mySide>=0 && matched!=mySide;
    }
    private boolean confirmedName(){
        return matched>=0 && matched==mySide && !boxChanged && nameError.isEmpty();
    }
    private String matchWarning(){
        if(otherSide())return "已选"+(mySide==0?"左":"右")+"侧，昵称在"+(matched==0?"左":"右")+"侧";
        if(!nameError.isEmpty())return nameError;
        if(boxChanged)return "请确认框内昵称";
        if(mySide<0&&matched>=0)return "请确认昵称所在位置";
        return "未识别到昵称";
    }
    private void save(){
        if(pixels==null)return;
        readDots();
        if(!dotsReady()){
            editSide=reader.count[0]<0?0:1;
            switchTab(false);
            new android.app.AlertDialog.Builder(this)
                .setTitle(missingDots())
                .setMessage("请使用对战或训练教官的横屏截图。训练营截图不可用。\n\n轻点头像旁的第一格，用加减键微调。两侧均识别后可保存，0 点有效。原设置已保留。")
                .setNegativeButton("重新选图",(d,k)->{setResult(PICK_AGAIN);finish();})
                .setPositiveButton("继续校准",null).show();
            return;
        }
        if(boxChanged&&boxMode)learn();
        readNames();
        if(confirmedName()){
            commit(false);
            return;
        }
        // An unverified glyph must never replace a working nickname template.
        // Don't silently change the selected mode when the user chose a side.
        boolean automatic=prefs.getInt("mode",Options.BOTH)==Options.AUTO;
        if(!automatic&&!otherSide()&&!boxChanged&&nameError.isEmpty()){
            commit(false);
            return;
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle(matchWarning())
            .setMessage("两侧奥义点均已识别。"+(automatic?"可选择「看双方」计时。":"计时模式不变。")
                    +"仅保存奥义点校准结果，保留原昵称设置。")
            .setNegativeButton("校准昵称",(d,k)->switchTab(true))
            .setPositiveButton(automatic?"保存并看双方":"只保存奥义点",(d,k)->commit(automatic)).show();
    }
    private void commit(boolean useBoth){
        if(!dotsReady())return;
        boolean nameOK=confirmedName();
        SharedPreferences.Editor editor=prefs.edit().remove("offsetX").remove("spacing");
        for(int i=0;i<(nameOK?values.length:6);i++)editor.putInt(KEYS[i],values[i]);
        if(nameOK&&!pending.isEmpty())editor.putString("template",pending);
        if(useBoth)editor.putInt("mode",Options.BOTH);
        editor.putBoolean("calibrated",true).putBoolean("nameMatched",nameOK);
        editor.apply();
        setResult(RESULT_OK);
        finish();
    }
    private boolean learn(){
        if(pixels==null || mySide<0)return false;
        NameReader probe=matcher("");
        String candidate=boxMode
                ?probe.learnBox(pixels,w,h,w*4,4,mySide,glyph.left,glyph.top,glyph.width(),glyph.height())
                :probe.learn(pixels,w,h,w*4,4,mySide,length);
        if(candidate.isEmpty()||matcher(candidate).identify(pixels,w,h,w*4,4)!=mySide){
            nameError=h<300?"请选择清晰的横屏原图":boxMode?
                    "未识别到昵称，请框选完整昵称":"未识别到昵称，请核对字数或框选";
            updateHint();
            return false;
        }
        checkpoint();
        nameError="";
        pending=candidate;
        boxChanged=false;
        readNames();refresh();
        return true;
    }
    private void choose(int side){
        if(mySide!=side){
            checkpoint();
            pending="";
            nameError="";
            boxChanged=false;
            mySide=side;
            readNames();
            if(boxMode)startBox();
        }
        refresh();
    }
    private void startBox(){
        if(pixels==null||mySide<0)return;
        int idx=6+mySide*2;
        float width=(length*15+8)*2.5f*scale;
        float x=w*.5f+((mySide==0?-375:950)+values[idx])*scale-width;
        float y=top+(45+values[idx+1])*scale;
        if(names!=null && matched==mySide){
            width=names.templateWidth()*2.5f*scale;
            x=names.matchX[mySide];y=names.matchY[mySide];
        }
        glyph.set(x,y,x+width,y+40*scale);
        constrainBox();
    }
    private void constrainBox(){
        float x0=mySide==0?0:w*.5f,x1=mySide==0?w*.5f:w;
        float l=Math.max(x0,Math.min(x1-glyph.width(),glyph.left));
        glyph.offsetTo(l,Math.max(0,Math.min(h-glyph.height(),glyph.top)));
    }
    private void boxMode(boolean on){
        if(pixels==null)return;
        if(on && mySide<0){
            Toast.makeText(this,"请先选择「我在左边」或「我在右边」",Toast.LENGTH_SHORT).show();return;
        }
        if(on==boxMode)return;
        checkpoint();
        boxMode=on;boxChanged=false;nameError="";
        if(on)startBox();
        refresh();
    }
    private void reset(){
        checkpoint();
        if(showName){
            for(int i=6;i<values.length;i++)values[i]=0;
            pending="";nameError="";boxMode=false;boxChanged=false;
            readNames();
        }else{
            System.arraycopy(DEFAULT,editSide*3,values,editSide*3,3);
        }
        refresh();
        Toast.makeText(this,showName?"昵称框已重置，原昵称已保留":"已恢复所选侧的自动定位",Toast.LENGTH_SHORT).show();
    }
    private void changeSide(int side){
        editSide=side;refresh();
    }
    private static int clamp(int v, int low, int high) {
        return Math.max(low, Math.min(high, v));
    }

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private LinearLayout group(boolean vertical) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private TextView text(String title, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(title);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void style(TextView v, boolean active) {
        v.setTextColor(active ? BG : TEXT);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3360e5c0),
                shape(active ? MINT : SURFACE, 10), null));
    }

    private TextView button(String title, Runnable action) {
        TextView v = text(title, 14, TEXT, true);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
        v.setPadding(dp(3), 0, dp(3), 0);
        style(v, false);
        v.setFocusable(true);
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private void add(LinearLayout parent, View child, int width, int height, float weight, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                width > 0 ? dp(width) : width, height > 0 ? dp(height) : height, weight);
        if (parent.getOrientation() == LinearLayout.VERTICAL) p.topMargin = dp(gap);
        else p.leftMargin = dp(gap);
        parent.addView(child, p);
    }

    private void createLayout() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        boolean compact=getResources().getConfiguration().screenHeightDp<390;
        rowHeight=compact?32:38;
        LinearLayout root = group(true);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, i) -> inset(v, i));
        LinearLayout bar = group(false);
        add(bar, button("取消", this::finish), 48, 36, 0, 0);
        status=text("截图校准",15,TEXT,true);
        status.setMaxLines(2);
        status.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,TypedValue.COMPLEX_UNIT_SP);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        example=new AlignmentExample(this,ALIGNED);
        add(bar,example.beside(status),0,40,1,10);
        undo=button("撤销",this::undoEdit);
        undo.setEnabled(false);undo.setAlpha(.4f);
        add(bar,undo,48,36,0,4);
        add(bar, button("重置当前", this::reset), 77, 36, 0, 4);
        save = button("保存", this::save);
        style(save, true);
        add(bar, save, 60, 36, 0, 6);
        add(root, bar, -1, 40, 0, 0);

        LinearLayout main = group(false);
        LinearLayout imageArea=group(true);
        preview = new Preview();
        add(imageArea,preview,-1,0,1,0);
        nameHint=text("",13,SUB,false);
        nameHint.setMaxLines(3);
        nameHint.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_SP);
        nameHint.setPadding(dp(4),0,dp(4),0);
        add(imageArea,nameHint,-1,compact?44:52,0,3);
        add(main,imageArea,0,-1,1,0);
        LinearLayout panel = group(true);
        panel.setBackground(shape(PANEL, 16));
        panel.setPadding(dp(8),dp(6),dp(8),dp(6));
        LinearLayout tabs = group(false);
        dotsTab = button("奥义点", () -> switchTab(false));
        nameTab = button("昵称", () -> switchTab(true));
        add(tabs,dotsTab,0,rowHeight,1,0);
        add(tabs,nameTab,0,rowHeight,1,6);
        add(panel,tabs,-1,rowHeight,0,0);
        controls = new ScrollView(this);
        LinearLayout content = group(true);
        dotsPanel = group(true);
        LinearLayout dotSides=group(false);
        dotLeft=button("校准左侧",()->changeSide(0));
        dotRight=button("校准右侧",()->changeSide(1));
        add(dotSides,dotLeft,0,rowHeight,1,0);
        add(dotSides,dotRight,0,rowHeight,1,6);
        add(dotsPanel,dotSides,-1,rowHeight,0,6);
        stepper(dotsPanel,0,"向内偏移");
        stepper(dotsPanel,1,"上下偏移");
        stepper(dotsPanel,2,"每格间距");
        add(content,dotsPanel,-1,-2,0,0);
        namePanel=group(true);
        LinearLayout sides=group(false);
        left=button("我在左边",()->choose(0));
        right=button("我在右边",()->choose(1));
        add(sides,left,0,rowHeight,1,0);
        add(sides,right,0,rowHeight,1,6);
        add(namePanel,sides,-1,rowHeight,0,4);
        LinearLayout modes=group(false);
        rangeButton=button("识别范围",()->boxMode(false));
        boxButton=button("框选昵称",()->boxMode(true));
        add(modes,rangeButton,0,rowHeight,1,0);
        add(modes,boxButton,0,rowHeight,1,6);
        add(namePanel,modes,-1,rowHeight,0,4);
        rangeTools=group(true);boxTools=group(true);
        stepper(rangeTools,3,"昵称字数");
        stepper(boxTools,4,"字框宽度");
        add(namePanel,rangeTools,-1,-2,0,0);
        add(namePanel,boxTools,-1,-2,0,0);
        LinearLayout arrows=group(false);
        add(arrows,text("微调",12,TEXT,false),34,rowHeight,0,0);
        arrow(arrows,"←","左",-1,0);
        arrow(arrows,"→","右",1,0);
        arrow(arrows,"↑","上",0,-1);
        arrow(arrows,"↓","下",0,1);
        add(namePanel,arrows,-1,rowHeight,0,4);
        add(content, namePanel, -1, -2, 0, 0);
        controls.addView(content);
        add(panel, controls, -1, 0, 1, 0);
        learn=button("识别昵称",this::learn);
        style(learn,true);
        add(panel,learn,-1,rowHeight,0,4);
        int width = getResources().getConfiguration().screenWidthDp;
        add(main, panel, clamp(width / 3, 206, 276), -1, 0, 10);
        add(root,main,-1,0,1,4);
        setContentView(root);
    }

    private WindowInsets inset(View v, WindowInsets i) {
        int l = i.getSystemWindowInsetLeft(), r = i.getSystemWindowInsetRight();
        if (Build.VERSION.SDK_INT >= 28 && i.getDisplayCutout() != null) {
            l = Math.max(l, i.getDisplayCutout().getSafeInsetLeft());
            r = Math.max(r, i.getDisplayCutout().getSafeInsetRight());
        }
        v.setPadding(l + dp(10), i.getSystemWindowInsetTop() + dp(4), r + dp(10),
                i.getSystemWindowInsetBottom() + dp(8));
        return i;
    }

    private void switchTab(boolean names) {
        showName = names;
        controls.scrollTo(0, 0);
        refresh();
    }

    private void stepper(LinearLayout parent, int index, String caption) {
        LinearLayout line = group(false);
        TextView title = text(caption, 13, TEXT, false);
        title.setSingleLine(true);
        title.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        add(line,title,0,rowHeight,1,0);
        TextView minus = button("−", () -> adjust(index, -1));
        minus.setContentDescription("减小" + caption);
        add(line,minus,36,rowHeight,0,2);
        labels[index] = text("", 14, MINT, true);
        labels[index].setGravity(Gravity.CENTER);
        labels[index].setSingleLine(true);
        labels[index].setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1,
                TypedValue.COMPLEX_UNIT_SP);
        add(line,labels[index],49,rowHeight,0,0);
        TextView plus = button("+", () -> adjust(index, 1));
        plus.setContentDescription("增大" + caption);
        add(line,plus,36,rowHeight,0,0);
        add(parent,line,-1,rowHeight,0,4);
    }

    private void arrow(LinearLayout group,String text,String direction,int dx,int dy){
        TextView key=button(text,()->nudge(dx,dy));
        key.setContentDescription("向"+direction+"微调昵称框");
        add(group,key,0,rowHeight,1,3);
    }
    private void nudge(int dx,int dy){
        if(pixels==null)return;
        if(mySide<0){
            Toast.makeText(this,"请先选择「我在左边」或「我在右边」",Toast.LENGTH_SHORT).show();
            return;
        }
        checkpoint();
        if(boxMode){
            glyph.offset(dx*2.5f*scale,dy*scale);
            changedBox();
        }else{
            int id=6+mySide*2;
            shiftBand(mySide,values[id]+dx*5,values[id+1]+dy*2);
        }
        readNames();
        refresh();
    }
    private void changedBox(){
        constrainBox();
        pending="";boxChanged=true;nameError="";
        includeGlyph(mySide);
    }
    private void shiftBand(int side,int x,int y){
        int id=6+side*2;
        int edgeX=Math.max(0,Math.round(w*.5f/scale-1080));
        int inward=side==0?1:-1;
        values[id]=inward*clamp(inward*x,-edgeX,100);
        values[id+1]=clamp(y,-27,280);
    }
    private void adjust(int index,int delta){
        if(pixels==null)return;
        checkpoint();
        if(index==3){
            length=clamp(length+delta,2,10);
            pending="";nameError="请重新识别昵称";readNames();
        }else if(index==4){
            float size=Math.max(80*scale,Math.min(415*scale,glyph.width()+delta*2.5f*scale));
            glyph.inset((glyph.width()-size)*.5f,0);
            changedBox();
            readNames();
        }else{
            int i=editSide*3+index;
            setDot(i,values[i]+delta);
        }
        refresh();
    }
    private void setDot(int key,int value){
        int param=key%3;
        int minX=Math.max(-300,Math.round(956-w*.5f/scale+17));
        values[key]=param==2?clamp(value,65,150):param==1?clamp(value,-112,240):clamp(value,minX,780);
    }
    private void readDots(){
        // A still frame may be sampled repeatedly after unrelated edits.
        // Clear the previous search hint so save verifies the selected geometry.
        reader.reset();
        reader.read(pixels,w,h,w*4,4,values[0],values[1],values[2],values[3],values[4],values[5]);
    }
    private void counters(){
        int p=editSide*3;
        for(int i=0;i<3;i++)labels[i].setText(values[p+i]+(i==2?"%":""));
        labels[3].setText(String.valueOf(length));
        if(boxMode&&scale>0){
            labels[4].setText(String.valueOf(Math.round(glyph.width()/scale)));
        }
    }
    private void refresh(){
        if(pixels!=null)readDots();
        counters();
        style(dotsTab,!showName);style(nameTab,showName);
        style(left,mySide==0);style(right,mySide==1);
        style(dotLeft,editSide==0);style(dotRight,editSide==1);
        style(rangeButton,!boxMode);style(boxButton,boxMode);
        save.setEnabled(pixels!=null);
        save.setAlpha(save.isEnabled()?1:.45f);
        learn.setEnabled(pixels!=null&&mySide!=-1);
        learn.setAlpha(learn.isEnabled()?1:.45f);
        learn.setVisibility(showName?View.VISIBLE:View.GONE);
        learn.setText(boxMode?"识别框内昵称":"识别昵称");
        dotsPanel.setVisibility(showName?View.GONE:View.VISIBLE);
        namePanel.setVisibility(showName?View.VISIBLE:View.GONE);
        rangeTools.setVisibility(boxMode?View.GONE:View.VISIBLE);
        boxTools.setVisibility(boxMode?View.VISIBLE:View.GONE);
        example.setVisibility(showName?View.GONE:View.VISIBLE);
        updateHint();
        preview.invalidate();
    }
    private void updateHint(){
        if(pixels==null){
            nameHint.setText("请使用对战或训练教官的横屏截图。训练营截图不可用。");
            return;
        }
        boolean found=dotsReady(),ok=confirmedName();
        String dots=found?"左 "+reader.count[0]+" 点　右 "+reader.count[1]+" 点":missingDots();
        String name=ok?(pending.isEmpty()?"昵称在":"已识别昵称 · ")+(matched==0?"左侧":"右侧"):matchWarning();
        status.setText(dots+"\n"+name);
        example.requestLayout();
        status.setTextColor(found&&ok?MINT:WARN);
        nameHint.setTextColor(!found||otherSide()?WARN:SUB);
        if(showName){
            String action=mySide<0?"请选择「我在左边」或「我在右边」。":boxMode?"轻点昵称居中，用加减键调整框宽。":
                    "设置括号内的字数，轻点「识别昵称」。";
            if(otherSide())action="请确认左右位置，重新识别昵称。";
            nameHint.setText(action+"方向键可微调。部分机型无法调整昵称框，可选「看双方」。");
        }else if(!found){
            nameHint.setText("请选择无遮挡的对战或训练教官截图，避开状态栏和特效。训练营截图不可用。轻点第一格，用加减键微调。");
        }else if(!ok){
            nameHint.setText(otherSide()?"请在「昵称」中确认左右位置，或选「看双方」。":
                    "0 点有效。「看双方」可直接保存，仅「自动判侧」需要识别昵称。");
        }else{
            nameHint.setText("0 点有效。拖动前三格可移动整排，拖动第四格可调整间距。确认后轻点「保存」。");
        }
    }

    // Search band and learned glyph are separate. The name moves along the band
    // when the length of the character title changes.
    private RectF band(int side){
        int i=6+side*2;
        float x=w*.5f+((side==0?-580:580)+values[i])*scale;
        float y=top+(65+values[i+1])*scale;
        return new RectF(x-500*scale,y-37.5f*scale,x+500*scale,y+37.5f*scale);
    }

    private final class Preview extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF main=new RectF(),drag=new RectF(),initialBox=new RectF();
        private final RectF[] crop={new RectF(),new RectF()},bounds={new RectF(),new RectF()};
        private final int[] original=new int[values.length];
        private int active=-1,edge,baseRow;
        private boolean changingSpace,zoomDrag,moved,inside;
        private float startX,startY,anchorX,anchorY,mainEnd;
        private final int slop=android.view.ViewConfiguration.get(CalibrationActivity.this).getScaledTouchSlop();

        Preview(){
            super(CalibrationActivity.this);
            setBackground(shape(PANEL,16));
            setContentDescription("在原图或放大图上拖动，校准左右位置");
            setClickable(true);
        }

        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            int vw=getWidth(),vh=getHeight();
            if(image==null){
                label(c,"正在读取截图…",dp(14),vh/2f,SUB);
                return;
            }
            float pad=dp(6);
            float bottom=vh*(showName?.56f:.50f);
            float fullScale=Math.min((vw-2*pad)/w,(vh-bottom-2*pad)/(h*.38f));
            if(fullScale<=0)return;
            float x=(vw-w*fullScale)*.5f;
            main.set(x,pad,x+w*fullScale,pad+h*fullScale);
            mainEnd=vh-bottom-pad;
            paint.setStyle(Paint.Style.FILL);
            int mainSave=c.save();
            c.clipRect(main.left,main.top,main.right,mainEnd);
            c.drawBitmap(image,null,main,paint);
            for(int side=0;side<2;side++)mark(c,main,side,false);
            c.restoreToCount(mainSave);
            for(int side=0;side<2;side++){
                RectF box=bounds[side];
                if(showName){
                    float y=vh-bottom+side*bottom*.5f;
                    box.set(pad,y,vw-pad,y+bottom*.5f-pad);
                }else{
                    float l=side==0?pad:vw*.5f+pad*.5f;
                    box.set(l,vh-bottom,l+(vw-pad*3)*.5f,vh-pad);
                }
                int first=side*4,value=reader.count[side];
                int color=showName?(side==mySide?MINT:SUB):value<0?WARN:MINT;
                String title=side==0?"左":"右";
                if(!showName&&active==side&&moved)title+=changingSpace?"  调间距":"  平移";
                else if(!showName)title+=value<0?"  未定位":"  "+value+" / 4";
                paint.setStyle(Paint.Style.FILL);paint.setColor(BG);
                c.drawRoundRect(box,dp(9),dp(9),paint);
                if(showName?side==mySide:side==editSide){
                    paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff3b8f84);paint.setStrokeWidth(dp(1));
                    c.drawRoundRect(box,dp(9),dp(9),paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                float cx,cy,zoom;
                if(showName){
                    RectF area=band(side);
                    boolean close=boxMode&&mySide==side;
                    cx=close?glyph.centerX():area.centerX();
                    cy=close?glyph.centerY():area.centerY();
                    zoom=Math.min((box.width()-dp(46))/(close?Math.max(465*scale,glyph.width()*1.6f):1080*scale),
                            (box.height()-dp(9))/((close?67:88)*scale));
                }else{
                    cx=(reader.x[first]+reader.x[first+3])*.5f;
                    cy=reader.y[first];
                    zoom=Math.min((box.width()-dp(8))/(222*scale),(box.height()-dp(26))/(77*scale));
                }
                zoom=Math.max(.01f,zoom);
                float ax=box.centerX()+(showName?dp(16):0)-zoom*cx;
                float ay=box.centerY()+(showName?0:dp(10))-zoom*cy;
                RectF dst=crop[side];
                if(active==side&&zoomDrag)dst.set(drag);
                else dst.set(ax,ay,ax+w*zoom,ay+h*zoom);
                int n=c.save();
                c.clipRect(box.left+(showName?dp(32):dp(3)),box.top+(showName?dp(2):dp(21)),
                        box.right-dp(3),box.bottom-dp(3));
                c.drawBitmap(image,null,dst,paint);
                mark(c,dst,side,true);
                c.restoreToCount(n);
                label(c,title,box.left+dp(8),showName?box.centerY():box.top+dp(11),color);
            }
        }

        private RectF map(RectF r,RectF dst){
            float q=dst.width()/w;
            return new RectF(dst.left+r.left*q,dst.top+r.top*q,dst.left+r.right*q,dst.top+r.bottom*q);
        }
        private void frame(Canvas c,RectF box,int color,boolean handles){
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xb0071220);paint.setStrokeWidth(dp(3));
            c.drawRoundRect(box,dp(3),dp(3),paint);
            paint.setColor(color);paint.setStrokeWidth(Math.max(1f,dp(1.25f)));
            c.drawRoundRect(box,dp(3),dp(3),paint);
            paint.setStyle(Paint.Style.FILL);
            if(handles){
                c.drawCircle(box.left,box.centerY(),dp(4),paint);
                c.drawCircle(box.right,box.centerY(),dp(4),paint);
            }
        }
        private void mark(Canvas c,RectF dst,int side,boolean detail){
            if(!showName){
                marks(c,dst,side*4,reader.count[side]<0?WARN:ALIGNED);
                return;
            }
            if(boxMode&&side==mySide){
                if(!detail)frame(c,map(band(side),dst),SUB,false);
                frame(c,map(glyph,dst),WARN,detail);
                return;
            }
            frame(c,map(band(side),dst),side==mySide?MINT:0xff8abcfb,false);
            if(names!=null&&matched==side&&names.matchX[side]>=0&&active!=side){
                float x=names.matchX[side],y=names.matchY[side];
                frame(c,map(new RectF(x,y,x+names.templateWidth()*scale*2.5f,y+40*scale),dst),WARN,false);
            }
        }

        private void label(Canvas canvas, String title, float x, float y, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextSize(dp(13));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText(title, x, y - (paint.ascent() + paint.descent()) / 2, paint);
        }

        private void marks(Canvas c, RectF dst, int first, int color) {
            float ratio = dst.width() / w;
            paint.setStyle(Paint.Style.STROKE);
            for (int i = first; i < first + 4; i++) {
                float px = dst.left + reader.x[i] * ratio, py = dst.top + reader.y[i] * ratio;
                float radius = Math.max(dp(2), 15f * scale * ratio);
                float line = Math.min(radius * .28f, i == first ? dp(2) : dp(1.35f));
                paint.setStrokeWidth(line * 2);
                paint.setColor(0xb0000000);
                c.drawCircle(px, py, radius, paint);
                paint.setStrokeWidth(line);
                paint.setColor(color);
                c.drawCircle(px, py, radius, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent event){
            if(image==null)return false;
            int action=event.getActionMasked();
            float px=event.getX(),py=event.getY();
            if(action==MotionEvent.ACTION_DOWN){
                int box=bounds[0].contains(px,py)?0:bounds[1].contains(px,py)?1:-1;
                if(box<0 && (!main.contains(px,py)||py>=mainEnd))return false;
                if(!showName&&box>=0&&py<bounds[box].top+dp(21)){
                    changeSide(box);return true;
                }
                active=box<0?(px<main.centerX()?0:1):box;
                if(showName&&boxMode&&active!=mySide){
                    active=-1;
                    Toast.makeText(CalibrationActivity.this,"选择「我在左边」或「我在右边」切换位置",Toast.LENGTH_SHORT).show();
                    return true;
                }
                if(!showName)changeSide(active);
                zoomDrag=box>=0;
                drag.set(zoomDrag?crop[active]:main);
                startX=px;startY=py;moved=false;edge=0;
                checkpoint();
                System.arraycopy(values,0,original,0,values.length);
                initialBox.set(glyph);
                float ratio=w/drag.width();
                float bx=(px-drag.left)*ratio,by=(py-drag.top)*ratio;
                if(showName){
                    if(boxMode){
                        float reach=Math.min(dp(18)*ratio,glyph.width()*.26f);
                        inside=glyph.contains(bx,by);
                        if(Math.abs(by-glyph.centerY())<=glyph.height()*.5f+dp(12)*ratio){
                            if(Math.abs(bx-glyph.left)<reach)edge=-1;
                            else if(Math.abs(bx-glyph.right)<reach)edge=1;
                        }
                    }
                }else{
                    int first=4*active,dir=active==0?1:-1;
                    anchorX=reader.x[first];
                    anchorY=reader.y[first];
                    baseRow=(anchorY-top)/scale-values[active*3+1]>148.5f?159:138;
                    float step=Math.abs(reader.x[first+1]-anchorX);
                    float along=(bx-anchorX)*dir;
                    inside=Math.abs(by-anchorY)<=Math.max(26*scale,dp(14)*ratio)
                            &&along>=-step*.85f&&along<=step*3.85f;
                    changingSpace=inside&&along>step*2.53f;
                }
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if(active<0)return true;
            if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                System.arraycopy(original,0,values,0,values.length);
                glyph.set(initialBox);active=-1;
                getParent().requestDisallowInterceptTouchEvent(false);
                refresh();return true;
            }
            if(action!=MotionEvent.ACTION_MOVE&&action!=MotionEvent.ACTION_UP)return true;
            float ratio=w/drag.width();
            float bx=(px-drag.left)*ratio,by=(py-drag.top)*ratio;
            float dx=(px-startX)*ratio,dy=(py-startY)*ratio;
            if(!moved&&Math.hypot(px-startX,py-startY)>=slop)moved=true;
            boolean done=action==MotionEvent.ACTION_UP;
            if(!moved&&!done)return true;
            if(showName){
                if(boxMode){
                    glyph.set(initialBox);
                    if(moved&&edge!=0){
                        float size=Math.max(80*scale,Math.min(415*scale,initialBox.width()+edge*dx));
                        if(edge>0)glyph.right=glyph.left+size;else glyph.left=glyph.right-size;
                    }else if(moved)glyph.offset(dx,dy);
                    else glyph.offset(bx-glyph.centerX(),by-glyph.centerY());
                    constrainBox();
                    if(done&&!initialBox.equals(glyph)){
                        changedBox();
                    }
                }else if(moved){
                    int id=6+active*2;
                    shiftBand(active,original[id]+Math.round(dx/scale),original[id+1]+Math.round(dy/scale));
                }else choose(active);
            }else if(moved||!inside){
                int dir=active==0?1:-1,key=active*3;
                if(changingSpace){
                    setDot(key+2,original[key+2]+Math.round(dir*dx/(1.008f*scale)));
                }else{
                    float x=inside?anchorX+dx:bx,y=inside?anchorY+dy:by;
                    setDot(key,Math.round(956+dir*((x-w*.5f)/scale-1)));
                    int row=inside?baseRow:((y-top)/scale-original[key+1]>148.5f?159:138);
                    setDot(key+1,Math.round((y-top)/scale-row));
                }
                // Render a fixed-size target while moving. Re-evaluate on release only.
                if(!done){
                    int first=active*4;
                    for(int i=0;i<4;i++){
                        reader.x[first+i]=w*.5f+scale*(1+dir*(values[key]-956+i*.336f*values[key+2]));
                        reader.y[first+i]=top+scale*((inside?baseRow:((by-top)/scale-original[key+1]>148.5f?159:138))+values[key+1]);
                    }
                }
            }
            if(done){
                int released=active;
                active=-1;
                getParent().requestDisallowInterceptTouchEvent(false);
                if(!showName){
                    readDots();
                    if(reader.count[released]<0&&!changingSpace&&(moved||!inside))snap(released);
                }else readNames();
                if(!moved)performClick();
                refresh();
            }else{
                counters();invalidate();
            }
            return true;
        }
    }

    // Keep manually picked text inside its search band. Do not shrink the band:
    // character names in front of a player nickname vary from round to round.
    private void includeGlyph(int side){
        RectF r=band(side);
        int i=6+side*2;
        if(glyph.left<r.left+2*scale)values[i]+=Math.round((glyph.left-r.left)/scale)-3;
        else if(glyph.right>r.right-2*scale)values[i]+=Math.round((glyph.right-r.right)/scale)+3;
        int dir=side==0?1:-1;
        values[i]=dir*clamp(dir*values[i],-Math.max(0,Math.round(w*.5f/scale-1080)),100);
        if(Math.abs(glyph.centerY()-r.centerY())>12*scale)
            values[i+1]=clamp(Math.round((glyph.centerY()-top)/scale-65),-27,280);
    }
    private void snap(int side){
        int i=side*3,x=values[i],y=values[i+1];
        int bestX=x,bestY=y,best=Integer.MAX_VALUE;
        // Search on release only, not on every move or game frame.
        for(int dx=-12;dx<=12;dx+=3){
            for(int dy=-12;dy<=12;dy+=3){
                int cost=dx*dx+dy*dy;
                if(cost>=best)continue;
                setDot(i,x+dx);setDot(i+1,y+dy);
                readDots();
                if(reader.count[side]>=0){
                    best=cost;bestX=values[i];bestY=values[i+1];
                }
            }
        }
        values[i]=bestX;values[i+1]=bestY;readDots();
    }
}
