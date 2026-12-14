package android.content;

/** Only used by the desktop tests, outside the Android app module. */
public interface SharedPreferences {
    int getInt(String key,int fallback);
    boolean getBoolean(String key,boolean fallback);
    String getString(String key,String fallback);
}
