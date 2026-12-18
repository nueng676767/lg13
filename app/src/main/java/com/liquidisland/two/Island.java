package com.liquidisland.two;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;

public class Island extends Drawable {
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  final RectF r = new RectF();
  int clear = 68, white = 10, blur = 35, gloss = 55, radius = 40, shine = 60;
  int dispersion = 22, refraction = 24, refractionOffset = 70;
  int color = 0xFFE8B030;
  boolean music, fx = true, showBars, ios = true, liquid = true, lens;
  Shader spec, sheen;
  String edge = "";
  float[] level = new float[6];
  Rect wave;
  Shader grad;
  String key = "";

  void read(SharedPreferences s) {
    clear = s.getInt("clear", 68);
    white = s.getInt("white", 10);
    blur = s.getInt("blur", 35);
    gloss = s.getInt("gloss", 55);
    radius = s.getInt("radius", 40);
    shine = s.getInt("shine", 60);
    dispersion = s.getInt("dispersion", 22);
    refraction = s.getInt("refraction", 24);
    refractionOffset = s.getInt("refractionOffset", 70);
    fx = s.getBoolean("fx", true);
    ios = s.getBoolean("ios", true);
    liquid = s.getBoolean("liquid", true);
    lens = s.getBoolean("lens", false);
  }

  float corner(float height) { return Math.min(radius * 3f, height / 2f); }

  final Drawable body = new Drawable() {
    final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF b = new RectF();
    public void draw(Canvas canvas) {
      b.set(getBounds());
      float rad = corner(b.height());
      q.setShader(null);
      q.setColor(((100 - clear) * 255 / 100) << 24);
      canvas.drawRoundRect(b, rad, rad, q);
      q.setColor((white * 128 / 100) << 24 | 0xFFFFFF);
      canvas.drawRoundRect(b, rad, rad, q);
    }
    public void setAlpha(int alpha) {}
    public void setColorFilter(ColorFilter filter) {}
    public int getOpacity() { return PixelFormat.TRANSLUCENT; }
  };

  @Override public void draw(Canvas canvas) {
    r.set(getBounds());
    r.inset(1, 1);
    float height = r.height();
    float rad = corner(height);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
    p.setColor(0);
    boolean big = height > 220;
    if (white > 0) {
      p.setColor((white * 128 / 100) << 24 | 0xFFFFFF);
      canvas.drawRoundRect(r, rad, rad, p);
      p.setColor(0);
    }

    if (music && fx) {
      String cacheKey = color + " " + r;
      if (!cacheKey.equals(key)) {
        key = cacheKey;
        grad = new LinearGradient(0, r.top + (big ? height * .3f : 0), big ? 0 : r.width(), r.bottom,
          color & 0x00FFFFFF,
          (color & 0x00FFFFFF) | (big ? 0x50000000 : 0x30000000),
          Shader.TileMode.CLAMP);
      }
      p.setShader(grad);
      canvas.drawRoundRect(r, rad, rad, p);
      p.setShader(null);
      Rect w = wave;
      if (w == null && showBars && big) {
        w = new Rect((int) r.right - 150, (int) r.top + 50, (int) r.right - 60, (int) r.top + 120);
      }
      if (w != null) {
        p.setColor(color);
        float step = w.width() / 6f;
        for (int i = 0; i < 6; i++) {
          float barHeight = Math.max(step * .6f, w.height() * level[i]);
          float x = w.left + i * step;
          canvas.drawRoundRect(x, w.exactCenterY() - barHeight / 2,
            x + step * .6f, w.exactCenterY() + barHeight / 2, step, step, p);
        }
      }
    }

    if (ios) {
      glass(canvas, rad);
      return;
    }
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(2);
    p.setColor((shine * 255 / 100) << 24 | 0xFFFFFF);
    canvas.drawRoundRect(r, rad, rad, p);
  }

  void glass(Canvas canvas, float rad) {
    String cacheKey = r.toString() + shine + " " + gloss;
    if (!cacheKey.equals(edge)) {
      edge = cacheKey;
      int alpha = Math.min(255, 120 + shine) << 24;
      spec = new LinearGradient(r.left, r.top, r.left + r.width() * .35f, r.bottom + r.width() * .25f,
        new int[]{alpha | 0xFFFFFF, 0x18FFFFFF, 0x10FFFFFF, alpha | 0xFFFFFF},
        new float[]{0, .3f, .7f, 1}, Shader.TileMode.CLAMP);
      sheen = new LinearGradient(0, r.top, 0, r.top + r.height() * .45f,
        (gloss * 120 / 100) << 24 | 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
    }
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFF000000);
    p.setShader(sheen);
    canvas.drawRoundRect(r, rad, rad, p);
    p.setShader(null);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(8);
    p.setColor(0x55000000);
    r.inset(4, 4);
    canvas.drawRoundRect(r, Math.max(0, rad - 4), Math.max(0, rad - 4), p);
    r.inset(-2.5f, -2.5f);
    p.setStrokeWidth(3);
    p.setColor(0xFF000000);
    p.setShader(spec);
    canvas.drawRoundRect(r, Math.max(0, rad - 1.5f), Math.max(0, rad - 1.5f), p);
    p.setShader(null);
  }

  @Override public void setAlpha(int alpha) {}
  @Override public void setColorFilter(ColorFilter filter) {}
  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
