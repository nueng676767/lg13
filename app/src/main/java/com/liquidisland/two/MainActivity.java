package com.liquidisland.two;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.qmdeve.liquidglass.widget.LiquidGlassView;

public class MainActivity extends Activity {
  SharedPreferences p;
  LinearLayout root;
  final Island d = new Island();
  final Handler h = new Handler(Looper.getMainLooper());
  View preview;
  FrameLayout previewStage, sampleSurface;
  LiquidGlassView glassPreview;

  final Runnable tick = new Runnable() {
    public void run() {
      double t = SystemClock.uptimeMillis() / 150.0;
      for (int i = 0; i < 6; i++) {
        d.level[i] = (float) (.25 + .7 * Math.abs(Math.sin(t * (.6 + i * .13) + i)));
      }
      if (d.fx) d.invalidateSelf();
      h.postDelayed(this, 70);
    }
  };

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    try {
      p = getSharedPreferences("glass", Context.MODE_WORLD_READABLE);
    } catch (SecurityException e) {
      p = getSharedPreferences("glass", 0);
      Toast.makeText(this, "ยังไม่ได้เปิดโมดูลใน LSPosed", Toast.LENGTH_LONG).show();
    }

    root = new LinearLayout(this);
    root.setOrientation(1);
    root.setPadding(48, 90, 48, 60);
    root.setBackgroundColor(0xFF000000);
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(0xFF000000);
    scroll.addView(root);
    setContentView(scroll);

    text("ตัวอย่าง Liquid Glass Dynamic Island (แตะเพื่อขยาย/ย่อ)");
    buildPreview();
    root.addView(previewStage, new LinearLayout.LayoutParams(-1, 480));
    shape(false);
    preview.setOnClickListener(v -> shape(preview.getLayoutParams().height < 200));

    toggle("เปลี่ยน Dynamic Bar (รีบูต System UI หลังเปลี่ยน)", "bar");
    toggle("เอฟเฟกต์เพลง", "fx");
    toggle("Liquid Glass Refraction ในหน้าตัวอย่างนี้", "liquid");
    toggle("เลนส์ Liquid Glass ใน Dynamic Bar จริง (ทดลอง อาจกระตุก)", "lens");
    toggle("Liquid Glass แบบ iOS", "ios");
    slider("ความมน", "radius", 40, 50);
    slider("แสงขอบกระจก", "shine", 60, 100);
    slider("ความใส", "clear", 68, 100);
    slider("ความขาว", "white", 10, 100);
    slider("ความวาว (ใช้กับโหมด iOS)", "gloss", 55, 100);
    slider("ความเบลอ", "blur", 35, 100);
    slider("Refraction / ความสูงการหักเห", "refraction", 24, 50);
    slider("Refraction Offset / ระยะหักเห", "refractionOffset", 70, 120);
    slider("Chromatic Dispersion / สีแยกขอบ", "dispersion", 22, 100);

    button("รีสตาร์ต System UI", () -> new Thread(() -> {
      try {
        Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.transsion.dynamicbar; pkill -f com.android.systemui"}).waitFor();
      } catch (Exception e) {
        h.post(() -> Toast.makeText(this, "รีสตาร์ตไม่สำเร็จ / ไม่ได้สิทธิ์รูท", Toast.LENGTH_LONG).show());
      }
    }).start());
    button("รีเซ็ตค่าเริ่มต้น", () -> { p.edit().clear().apply(); recreate(); });
  }

  void buildPreview() {
    previewStage = new FrameLayout(this);
    GradientDrawable wallpaper = new GradientDrawable(
      GradientDrawable.Orientation.TL_BR,
      new int[]{0xFF193D39, 0xFFB5D7A1, 0xFFE5F2C8, 0xFF315B55});
    previewStage.setBackground(wallpaper);

    sampleSurface = new FrameLayout(this);
    sampleSurface.setBackgroundColor(Color.TRANSPARENT);
    TextView label = new TextView(this);
    label.setText("LIQUID  /  GLASS  /  REFRACTION");
    label.setTextColor(0xBFFFFFFF);
    label.setTextSize(16);
    label.setLetterSpacing(.12f);
    label.setGravity(Gravity.CENTER);
    FrameLayout.LayoutParams labelLp = new FrameLayout.LayoutParams(-1, 72, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    labelLp.bottomMargin = 38;
    sampleSurface.addView(label, labelLp);
    addGlassTile(sampleSurface, 0xFF182A4A, Gravity.CENTER, 155, 78, 15, -24);
    addGlassTile(sampleSurface, 0xFF214B3D, Gravity.BOTTOM | Gravity.RIGHT, 92, 92, 18, 22);
    addGlassTile(sampleSurface, 0xFF31526A, Gravity.BOTTOM | Gravity.LEFT, 96, 116, 20, 28);
    previewStage.addView(sampleSurface, new FrameLayout.LayoutParams(-1, -1));

    preview = new View(this);
    d.read(p);
    d.music = true;
    d.showBars = false;
    preview.setBackground(d.body);
    preview.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> d.setBounds(0, 0, r - l, b - t));
    previewStage.addView(preview);

    glassPreview = new LiquidGlassView(this);
    glassPreview.setClickable(false);
    glassPreview.setFocusable(false);
    glassPreview.bind(sampleSurface);
    previewStage.addView(glassPreview);
    applyGlassPreview();
  }

  void addGlassTile(FrameLayout parent, int color, int gravity, int width, int height, int radius, int margin) {
    View tile = new View(this);
    GradientDrawable shape = new GradientDrawable();
    shape.setColor(color);
    shape.setCornerRadius(dp(radius));
    shape.setStroke(dp(2), 0x77FFFFFF);
    tile.setBackground(shape);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(width), dp(height), gravity);
    lp.setMargins(dp(margin), dp(margin), dp(margin), dp(margin));
    parent.addView(tile, lp);
  }

  int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

  void applyGlassPreview() {
    if (glassPreview == null) return;
    d.read(p);
    glassPreview.setVisibility(p.getBoolean("liquid", true) ? View.VISIBLE : View.GONE);
    glassPreview.setCornerRadius(dp(Math.max(12, Math.min(99, p.getInt("radius", 40)))));
    glassPreview.setRefractionHeight(dp(Math.max(12, Math.min(50, p.getInt("refraction", 24)) )));
    glassPreview.setRefractionOffset(dp(Math.max(20, Math.min(120, p.getInt("refractionOffset", 70)))));
    glassPreview.setDispersion(Math.max(0f, Math.min(1f, p.getInt("dispersion", 22) / 100f)));
    glassPreview.setBlurRadius(dp(Math.max(0f, Math.min(16f, p.getInt("blur", 35) / 8f))));
    glassPreview.setTintColorRed(1f);
    glassPreview.setTintColorGreen(1f);
    glassPreview.setTintColorBlue(1f);
    glassPreview.setTintAlpha(Math.max(0f, Math.min(.22f, (100 - p.getInt("clear", 68)) / 100f * .22f)));
    glassPreview.setDraggableEnabled(false);
    glassPreview.setElasticEnabled(false);
    glassPreview.setTouchEffectEnabled(false);
    glassPreview.invalidate();
  }

  void shape(boolean big) {
    int width = big ? -1 : dp(300);
    int height = big ? dp(250) : dp(110);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, height, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    lp.topMargin = dp(24);
    lp.leftMargin = lp.rightMargin = dp(12);
    preview.setLayoutParams(lp);
    FrameLayout.LayoutParams glassLp = new FrameLayout.LayoutParams(width, height, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    glassLp.topMargin = dp(24);
    glassLp.leftMargin = glassLp.rightMargin = dp(12);
    glassPreview.setLayoutParams(glassLp);
    d.wave = big ? new android.graphics.Rect(dp(220), dp(45), dp(285), dp(105))
                 : new android.graphics.Rect(dp(205), dp(30), dp(260), dp(80));
    d.invalidateSelf();
  }

  void text(String value) {
    TextView v = new TextView(this);
    v.setText(value);
    v.setTextColor(-1);
    v.setTextSize(15);
    v.setPadding(0, 36, 0, 16);
    root.addView(v);
  }

  void toggle(String title, String key) {
    Switch s = new Switch(this);
    s.setText(title);
    s.setTextColor(-1);
    s.setPadding(0, 28, 0, 16);
    s.setChecked(p.getBoolean(key, !key.equals("lens")));
    s.setOnCheckedChangeListener((v, on) -> {
      p.edit().putBoolean(key, on).apply();
      d.read(p);
      applyGlassPreview();
      d.invalidateSelf();
    });
    root.addView(s);
  }

  void slider(String title, String key, int def, int max) {
    text(title);
    SeekBar s = new SeekBar(this);
    s.setMax(max);
    s.setProgress(p.getInt(key, def));
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar b, int value, boolean user) {
        p.edit().putInt(key, value).apply();
        d.read(p);
        applyGlassPreview();
        d.invalidateSelf();
        d.body.invalidateSelf();
      }
      public void onStartTrackingTouch(SeekBar b) {}
      public void onStopTrackingTouch(SeekBar b) {}
    });
    root.addView(s);
  }

  void button(String title, Runnable action) {
    Button b = new Button(this);
    b.setText(title);
    b.setOnClickListener(v -> action.run());
    root.addView(b);
  }

  @Override protected void onResume() { super.onResume(); h.post(tick); }
  @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }
}
