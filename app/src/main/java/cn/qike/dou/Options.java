package cn.qike.dou;

import android.content.SharedPreferences;

final class Options {
    static final int AUTO = 0, LEFT = 1, RIGHT = 2, BOTH = 3;
    static final String[] MODES = {"自动判侧", "只看左", "只看右", "看双方"};
    static final int CLASSIC = 0, NUMBERS = 1, WOOD = 5;
    static final String[] STYLES = {"经典卡", "纯数字", "胶囊", "四点条", "迷你", "木头替身", "冰晶玻璃"};
    final int mode, height, interval, frames, duration, style, opacity, size;
    final int leftX, leftY, leftSpacing, rightX, rightY, rightSpacing;
    final int nameXL,nameYL,nameXR,nameYR,precision,regularPrecision,woodPrecision;
    final boolean woodLabels;
    final boolean ignore, single, debug, lock, hideIdle;
    final String template;
    final String sizeKey;

    Options(SharedPreferences p) {
        mode = p.getInt("mode", BOTH);
        height = p.getInt("height", 540);
        interval = p.getInt("interval", 80);
        frames = p.getInt("frames", 2);
        duration = p.getInt("duration", 15000);
        leftX = p.getInt("leftX", p.getInt("offsetX", 0));
        rightX = p.getInt("rightX", p.getInt("offsetX", 0));
        leftY = p.getInt("leftY", 0);
        rightY = p.getInt("rightY", 0);
        leftSpacing = p.getInt("leftSpacing", p.getInt("spacing",100));
        rightSpacing = p.getInt("rightSpacing", p.getInt("spacing",100));
        nameXL=p.getInt("nameXL",0);
        nameYL=p.getInt("nameYL",0);
        nameXR=p.getInt("nameXR",0);
        nameYR=p.getInt("nameYR",0);
        template = p.getString("template", "");
        style = p.getInt("style", WOOD);
        opacity = p.getInt("opacity", 86);
        // The old shared preference was relative to a larger, density-based wood icon.
        sizeKey = "styleSize" + style;
        size = p.getInt(sizeKey, style==WOOD ? 100 : p.getInt("size",100));
        ignore = p.getBoolean("ignore", true);
        single = p.getBoolean("single", true);
        debug = p.getBoolean("debug", false);
        lock = p.getBoolean("overlayLocked", false);
        hideIdle = p.getBoolean("hideIdle", false);
        regularPrecision = p.getInt("precision", p.getBoolean("decimals",false)?2:1);
        woodPrecision = p.getInt("woodPrecision",1);
        woodLabels = p.getBoolean("woodLabels",false);
        precision = style==WOOD ? woodPrecision : regularPrecision;
    }

    boolean nameChanged(Options b){
        return b==null || !template.equals(b.template) || nameXL!=b.nameXL || nameYL!=b.nameYL ||
               nameXR!=b.nameXR || nameYR!=b.nameYR;
    }
    boolean needsReset(Options b) {
        return b==null || height!=b.height || leftX!=b.leftX || leftY!=b.leftY ||
                rightX!=b.rightX || rightY!=b.rightY || leftSpacing!=b.leftSpacing || rightSpacing!=b.rightSpacing;
    }
}
