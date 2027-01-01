package com.glintwork.app;
import com.glintwork.app.ISound;
import android.os.ParcelFileDescriptor;
import android.view.SurfaceControl;
// The complete list of things the helper can do. There is no "run any command" on purpose.
interface IHelper {
    int lightCount();
    oneway void setHiLight(boolean on, int effect, int rgb, float brightness);
    oneway void stop();
    // Turns single apps down. Levels are 0 to 100.
    oneway void setAppVolumes(in String[] apps, in int[] levels);
    // Lets PXLnation itself change protected settings. Android keeps this after a restart.
    boolean allowSettings();
    // Changes one of a short, fixed list of display settings. A null value puts Android's own default back.
    boolean setDisplay(String key, String value);
    // Hides notification icons while the capsule is out. Undone when the app or the helper stops.
    oneway void tidyStatusBar(boolean on);
    // Makes room for the second pill: hides the signal, Wi-Fi and battery icons. Android itself undoes this if the helper ever dies.
    oneway void hideIcons(boolean on);
    // Turns Android's own Live Updates for one app off or back on, the same switch as in that app's notification settings.
    boolean liveUpdates(String app, boolean on);
    // Pauses or wakes one app, the same way Digital Wellbeing does.
    boolean pauseApp(String app, boolean paused);
    // Reports how loud one music app is, for the bars in the capsule. Null stops it.
    oneway void listen(ISound to, String app);
    // HiLight with every option: one color per light, speed in percent, comet length in lights, and direction.
    oneway void setLights(boolean on, int effect, in int[] colors, float brightness, int speed, int size, boolean back);
    // Takes one screenshot, only when a gesture you chose asks for it. Nothing is kept.
    ParcelFileDescriptor capture();
    // Reads the Quick Settings layout, or puts a saved one in place.
    String tiles();
    boolean setTiles(String list);
    // The capsule shows pop-ups instead of Android. If the app goes away meanwhile, the helper turns Android's back on.
    oneway void guardPopUps(boolean on);
    // Screen brightness as Android's own slider sees it: the level now, the lowest and the highest allowed at the moment. Null if unknown.
    float[] brightness();
    // Sets that level at once while a finger slides. With keep, it also stays afterwards.
    boolean setBrightness(float level, boolean keep);
    // Bends the sides of the screen like glass. Android shows a stretched copy of itself there, and no picture is ever handed over. A band of 0 stops it.
    // The empty frame the glass is shown in. PXLnation hangs it below Android's own gestures, so going back still works.
    SurfaceControl glassFrame();
    oneway void glass(int band, int percent, int sides, int width, int top, int bottom);
}
