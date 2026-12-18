package com.liquidisland.two;

import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.media.audiofx.Visualizer;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.qmdeve.liquidglass.widget.LiquidGlassView;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.*;
import java.util.regex.Pattern;

public class Hook implements IXposedHookLoadPackage {
  static final Pattern BAR = Pattern.compile("(?i)dynamic.?bar|dynamic.?island|island|capsule");
  static final Pattern WAVE = Pattern.compile("(?i)wave|rhythm|visuali|spectrum");
  final Map<View, Island> mine = new WeakHashMap<>();
  final Map<View, ViewTreeObserver.OnGlobalLayoutListener> roots = new WeakHashMap<>();
  final Map<View, LiquidGlassView> lenses = new WeakHashMap<>();
  final Map<View, ViewGroup> lensHosts = new WeakHashMap<>();
  XSharedPreferences prefs;
  Visualizer vis;
  byte[] buf;
  boolean visFailed;
  int errors;

  @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
    if (lp.packageName.equals("com.liquidisland.two")) return;
    final boolean bar = lp.packageName.equals("com.transsion.dynamicbar");
    prefs = new XSharedPreferences("com.liquidisland.two", "glass");
    XposedBridge.hookAllMethods(XposedHelpers.findClass("android.view.WindowManagerGlobal", null), "addView", new XC_MethodHook() {
      @Override protected void afterHookedMethod(MethodHookParam method) {
        prefs.reload();
        if (!prefs.getBoolean("bar", true)) return;
        final View root = (View) method.args[0];
        String id = root.getClass().getName();
        if (method.args[1] instanceof WindowManager.LayoutParams) {
          id += " " + ((WindowManager.LayoutParams) method.args[1]).getTitle();
        }
        if (bar) {
          if (!(method.args[1] instanceof WindowManager.LayoutParams)
              || ((WindowManager.LayoutParams) method.args[1]).type < 2000) return;
        } else if (!BAR.matcher(id).find()) return;
        errors = 0;
        XposedBridge.log("LiquidGlass bar: " + id);
        final long[] last = {0};
        final Runnable scan = () -> {
          last[0] = SystemClock.uptimeMillis();
          if (errors < 3) try { find(root); } catch (Throwable error) { fail(error); }
        };
        ViewTreeObserver.OnGlobalLayoutListener old = roots.get(root);
        if (old != null) root.getViewTreeObserver().removeOnGlobalLayoutListener(old);
        ViewTreeObserver.OnGlobalLayoutListener listener = () -> {
          root.removeCallbacks(scan);
          if (SystemClock.uptimeMillis() - last[0] > 500) scan.run();
          else root.postDelayed(scan, 500);
        };
        roots.put(root, listener);
        root.getViewTreeObserver().addOnGlobalLayoutListener(listener);
        root.postDelayed(scan, 350);
      }
    });
  }

  /* Only attach to a real container; this prevents treating album art/text as the island shell. */
  void find(View view) {
    if (view.getVisibility() != View.VISIBLE) return;
    if (view instanceof ViewGroup && view.getBackground() != null
        && view.getWidth() > 200 && view.getHeight() > 60
        && view.getHeight() < view.getResources().getDisplayMetrics().heightPixels * .6f
        && !(view.getBackground() instanceof ColorDrawable
          && ((ColorDrawable) view.getBackground()).getAlpha() == 0)) {
      if (!mine.containsKey(view)) attach(view);
      return;
    }
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) find(group.getChildAt(i));
    }
  }

  void attach(View view) {
    final Island island = new Island();
    island.read(prefs);
    mine.put(view, island);
    /* Never replace or null the app's own backgrounds: the bar's expand/collapse code may read or cast them.
       Keep the original drawable objects and only change their alpha (original alphas are kept to restore). */
    final Drawable blur = blurOf(view);
    if (blur != null) view.getOverlay().add(blur);
    view.getOverlay().add(island);
    if (island.lens) addLens(view, island);

    final Map<Drawable, int[]> saved = new WeakHashMap<>();
    style(blur, island, view);
    final Handler handler = new Handler(Looper.getMainLooper());
    final long[] lastStrip = {0};
    final ViewTreeObserver.OnPreDrawListener keep = () -> {
      long now = SystemClock.uptimeMillis();
      if (island.getBounds().width() != view.getWidth() || island.getBounds().height() != view.getHeight()) {
        island.setBounds(0, 0, view.getWidth(), view.getHeight());
        if (blur != null) blur.setBounds(0, 0, view.getWidth(), view.getHeight());
        style(blur, island, view);
        if (now - lastStrip[0] > 300) { lastStrip[0] = now; strip(view, view, saved); }
      }
      tint(view.getBackground(), tintAlpha(island), saved);
      LiquidGlassView currentLens = lenses.get(view);
      ViewGroup host = lensHosts.get(view);
      if (currentLens != null && host != null) positionLens(view, host, currentLens);
      return true;
    };
    view.getViewTreeObserver().addOnPreDrawListener(keep);
    view.post(() -> { try { strip(view, view, saved); } catch (Throwable error) { fail(error); } });

    handler.post(new Runnable() {
      long last;
      View wave;
      Bitmap seen;
      Boolean wasPlaying;
      boolean dumped;
      public void run() {
        if (errors >= 3 || !view.isAttachedToWindow() || mine.get(view) != island) {
          view.getViewTreeObserver().removeOnPreDrawListener(keep);
          view.getOverlay().remove(island);
          if (blur != null) view.getOverlay().remove(blur);
          removeLens(view);
          for (Map.Entry<Drawable, int[]> entry : saved.entrySet()) {
            try { entry.getKey().setAlpha(entry.getValue()[0]); } catch (Throwable ignored) {}
          }
          if (wave != null) wave.setAlpha(1f);
          if (mine.get(view) == island) mine.remove(view);
          release();
          return;
        }
        try {
          AudioManager audio = (AudioManager) view.getContext().getSystemService("audio");
          boolean playing = view.isShown() && audio != null && audio.isMusicActive();
          boolean stateChanged = wasPlaying == null || wasPlaying != playing;
          wasPlaying = playing;
          if (!dumped && view.isShown() && view.getHeight() > 200) {
            dumped = true;
            if (prefs.getBoolean("debug", false)) dump(view, 0);
          }

          long now = SystemClock.uptimeMillis();
          if (now - last > 1500) {
            last = now;
            prefs.reload();
            island.read(prefs);
            style(blur, island, view);
            island.invalidateSelf();
            tint(view.getBackground(), tintAlpha(island), saved);
            strip(view, view, saved);
            if (island.lens) {
              if (lenses.get(view) == null) addLens(view, island);
              LiquidGlassView lens = lenses.get(view);
              if (lens != null) styleLens(lens, island, view);
            } else {
              removeLens(view);
            }
            ImageView artwork = art(view, null);
            if (artwork != null && artwork.getDrawable() instanceof BitmapDrawable) {
              Bitmap bitmap = ((BitmapDrawable) artwork.getDrawable()).getBitmap();
              if (bitmap != null && !bitmap.isRecycled() && bitmap != seen
                  && (seen == null || seen.isRecycled() || !bitmap.sameAs(seen))) {
                seen = bitmap;
                island.color = colorOf(bitmap, island.color);
              }
            }
            View foundWave = wave(view, view);
            if (foundWave != wave && wave != null) wave.setAlpha(1f);
            wave = foundWave;
          }

          island.music = playing;
          if (wave != null) {
            float targetAlpha = playing && island.fx ? 0f : 1f;
            if (Math.abs(wave.getAlpha() - targetAlpha) > .01f) wave.setAlpha(targetAlpha);
            Rect rect = new Rect(0, 0, wave.getWidth(), wave.getHeight());
            try {
              ((ViewGroup) view).offsetDescendantRectToMyCoords(wave, rect);
              island.wave = rect;
            } catch (Exception ignored) { island.wave = null; }
          } else island.wave = null;

          if (playing && island.fx) {
            levels(island.level);
            island.invalidateSelf();
          } else {
            if (stateChanged) island.invalidateSelf();
            if (!playing || !island.fx) release();
          }
        } catch (Throwable error) { fail(error); }
        handler.postDelayed(this, island.music && island.fx ? 90 : 400);
      }
    });
  }

  void addLens(View target, Island island) {
    if (!(target instanceof ViewGroup) || !(target.getParent() instanceof ViewGroup)) return;
    try {
      ViewGroup host = (ViewGroup) target.getParent();
      LiquidGlassView lens = new LiquidGlassView(target.getContext());
      lens.setClickable(false);
      lens.setFocusable(false);
      lens.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      lens.bind((ViewGroup) target);
      styleLens(lens, island, target);
      host.getOverlay().add(lens);
      lenses.put(target, lens);
      lensHosts.put(target, host);
      positionLens(target, host, lens);
    } catch (Throwable error) {
      XposedBridge.log("LiquidGlass: Open Source lens unavailable; native glass fallback: " + error);
      removeLens(target);
    }
  }

  void styleLens(LiquidGlassView lens, Island island, View target) {
    float density = target.getResources().getDisplayMetrics().density;
    lens.setCornerRadius(Math.max(12, Math.min(99, island.radius)) * density);
    lens.setRefractionHeight(Math.max(12, Math.min(50, island.refraction)) * density);
    lens.setRefractionOffset(Math.max(20, Math.min(120, island.refractionOffset)) * density);
    lens.setDispersion(Math.max(0f, Math.min(1f, island.dispersion / 100f)));
    lens.setBlurRadius(Math.max(0f, Math.min(16f, island.blur / 8f)) * density);
    lens.setTintColorRed(1f);
    lens.setTintColorGreen(1f);
    lens.setTintColorBlue(1f);
    lens.setTintAlpha(Math.max(0f, Math.min(.22f, (100 - island.clear) / 100f * .22f)));
    lens.setDraggableEnabled(false);
    lens.setElasticEnabled(false);
    lens.setTouchEffectEnabled(false);
    lens.invalidate();
  }

  void positionLens(View target, ViewGroup host, LiquidGlassView lens) {
    int width = target.getWidth();
    int height = target.getHeight();
    if (width <= 0 || height <= 0) return;
    int left = Math.round(target.getX());
    int top = Math.round(target.getY());
    if (lens.getLeft() != left || lens.getTop() != top
        || lens.getWidth() != width || lens.getHeight() != height) {
      int wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
      int hSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY);
      lens.measure(wSpec, hSpec);
      lens.layout(left, top, left + width, top + height);
    }
    if (lens.getVisibility() != target.getVisibility()) lens.setVisibility(target.getVisibility());
  }

  void removeLens(View target) {
    LiquidGlassView lens = lenses.remove(target);
    ViewGroup host = lensHosts.remove(target);
    if (lens != null && host != null) {
      try { host.getOverlay().remove(lens); } catch (Throwable ignored) {}
    }
  }

  float dp(View view, float value) { return value * view.getResources().getDisplayMetrics().density; }

  Drawable blurOf(View view) {
    try {
      return (Drawable) XposedHelpers.callMethod(
        XposedHelpers.callMethod(view, "getViewRootImpl"), "createBackgroundBlurDrawable");
    } catch (Throwable error) {
      XposedBridge.log("LiquidGlass: system blur unavailable " + error);
      return null;
    }
  }

  void style(Drawable blur, Island island, View view) {
    if (blur == null) return;
    try {
      XposedHelpers.callMethod(blur, "setBlurRadius", island.blur);
      XposedHelpers.callMethod(blur, "setCornerRadius", island.corner(view.getHeight()));
    } catch (Throwable error) {
      XposedBridge.log("LiquidGlass: cannot style native blur " + error);
    }
  }

  int tintAlpha(Island island) {
    return Math.max(0, Math.min(255, (100 - island.clear) * 255 / 100));
  }

  /* Only changes alpha on the app's own drawable (same object, same type); remembers the original alpha. */
  void tint(Drawable drawable, int alpha, Map<Drawable, int[]> saved) {
    if (drawable == null) return;
    try {
      Drawable d = drawable.mutate();
      int[] state = saved.get(d);
      if (state == null) { state = new int[]{d.getAlpha(), -1}; saved.put(d, state); }
      if (state[1] != alpha) { d.setAlpha(alpha); state[1] = alpha; }
    } catch (Throwable ignored) {}
  }

  void strip(View top, View view, Map<Drawable, int[]> saved) {
    if (!(view instanceof ViewGroup)) return;
    ViewGroup group = (ViewGroup) view;
    for (int i = 0; i < group.getChildCount(); i++) {
      View child = group.getChildAt(i);
      Drawable bg = child.getBackground();
      boolean interactive = child.isClickable() || child.isLongClickable() || child.isFocusable()
          || child.hasOnClickListeners() || bg instanceof RippleDrawable || bg instanceof StateListDrawable;
      if (!(child instanceof ImageView) && bg != null && !interactive
          && child.getWidth() >= top.getWidth() * .9f
          && child.getHeight() >= top.getHeight() * .8f) tint(bg, 0, saved);
      strip(top, child, saved);
    }
  }

  void dump(View view, int depth) {
    String id = "";
    try { if (view.getId() != View.NO_ID) id = view.getResources().getResourceEntryName(view.getId()); }
    catch (Exception ignored) {}
    XposedBridge.log("LiquidGlass tree " + depth + " " + view.getClass().getName() + " " + id
      + " " + view.getWidth() + "x" + view.getHeight());
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) dump(group.getChildAt(i), depth + 1);
    }
  }

  ImageView art(View view, ImageView best) {
    if (view instanceof ImageView && view.isShown() && view.getWidth() > 60
        && ((ImageView) view).getDrawable() instanceof BitmapDrawable
        && (best == null || view.getWidth() > best.getWidth())) best = (ImageView) view;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) best = art(group.getChildAt(i), best);
    }
    return best;
  }

  View wave(View top, View view) {
    if (!view.isShown() || (view != top && view.isClickable() && !(view instanceof ViewGroup))) return null;
    if (view != top && !view.isClickable() && view.getWidth() >= 30
        && view.getWidth() <= 250 && view.getHeight() <= 150) {
      String name = view.getClass().getSimpleName();
      try { if (view.getId() != View.NO_ID) name += view.getResources().getResourceEntryName(view.getId()); }
      catch (Exception ignored) {}
      if (WAVE.matcher(name).find()) return view;
    }
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        View result = wave(top, group.getChildAt(i));
        if (result != null) return result;
      }
    }
    return null;
  }

  void release() {
    if (vis != null) {
      try { vis.release(); } catch (Throwable ignored) {}
      vis = null;
      buf = null;
    }
  }

  void fail(Throwable error) {
    errors++;
    XposedBridge.log("LiquidGlass error: " + android.util.Log.getStackTraceString(error));
  }

  int colorOf(Bitmap bitmap, int old) {
    try {
      if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() < 1 || bitmap.getHeight() < 1) return old;
      long red = 0, green = 0, blue = 0;
      int count = 0;
      for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
          int px = Math.min(bitmap.getWidth() - 1, (x * 2 + 1) * bitmap.getWidth() / 8);
          int py = Math.min(bitmap.getHeight() - 1, (y * 2 + 1) * bitmap.getHeight() / 8);
          int color = bitmap.getPixel(px, py);
          if (Color.alpha(color) < 32) continue;
          red += Color.red(color); green += Color.green(color); blue += Color.blue(color); count++;
        }
      }
      if (count == 0) return old;
      int average = Color.rgb((int) (red / count), (int) (green / count), (int) (blue / count));
      float[] hsv = new float[3];
      Color.colorToHSV(average, hsv);
      hsv[1] = Math.min(1f, hsv[1] * 1.5f);
      hsv[2] = Math.max(.85f, hsv[2]);
      return Color.HSVToColor(hsv);
    } catch (Throwable error) { return old; }
  }

  void levels(float[] out) {
    boolean real = false;
    try {
      if (vis == null && !visFailed) {
        vis = new Visualizer(0);
        vis.setCaptureSize(Visualizer.getCaptureSizeRange()[0]);
        vis.setEnabled(true);
        buf = new byte[vis.getCaptureSize()];
      }
      if (vis != null && buf != null && vis.getWaveForm(buf) == Visualizer.SUCCESS) {
        int n = Math.max(1, buf.length / 6);
        for (int i = 0; i < 6; i++) {
          float max = 0;
          for (int k = i * n; k < Math.min(buf.length, (i + 1) * n); k++) {
            max = Math.max(max, Math.abs((buf[k] & 255) - 128) / 128f);
          }
          if (max > .02f) real = true;
          out[i] = Math.max(Math.min(1f, max * 1.6f), out[i] * .75f);
        }
      }
    } catch (Throwable error) {
      visFailed = true;
      XposedBridge.log("LiquidGlass: audio visualizer unavailable " + error);
      release();
    }
    if (!real) {
      double t = SystemClock.uptimeMillis() / 150.0;
      for (int i = 0; i < 6; i++) out[i] = (float) (.25 + .7 * Math.abs(Math.sin(t * (.6 + i * .13) + i)));
    }
  }
}
