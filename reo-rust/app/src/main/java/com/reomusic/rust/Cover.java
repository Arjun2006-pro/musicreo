package com.reomusic.rust;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Draw a record when a file doesn't carry cover art. No frame loop while idle. */
final class Cover extends View {
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private Bitmap art;
  private int tone;
  private static final int[][] PAIRS = {
    {0xff6463ed, 0xff6ae9ee},
    {0xffbd5680, 0xffffc474},
    {0xff2e697a, 0xff70efc3},
    {0xff7953c2, 0xffefa6fb},
    {0xffbd6643, 0xffffce8c}
  };

  Cover(Context c) {
    super(c);
  }

  void update(int id, Bitmap img) {
    tone = Math.floorMod(id, PAIRS.length);
    art = img;
    invalidate();
  }

  @Override
  protected void onDraw(Canvas c) {
    float w = Math.min(getWidth(), getHeight());
    if (w <= 0) return;
    c.save();
    c.translate((getWidth() - w) / 2, (getHeight() - w) / 2);
    c.scale(w / 320, w / 320);
    if (art != null) {
      int dx = art.getWidth(), dy = art.getHeight(), s = Math.min(dx, dy);
      Path clip = new Path();
      clip.addRoundRect(new RectF(0, 0, 320, 320), 26, 26, Path.Direction.CW);
      c.clipPath(clip);
      c.drawBitmap(
          art,
          new Rect((dx - s) / 2, (dy - s) / 2, (dx + s) / 2, (dy + s) / 2),
          new RectF(0, 0, 320, 320),
          p);
    } else {
      int[] pair = PAIRS[tone];
      p.setShader(new LinearGradient(0, 310, 290, 0, pair[0], pair[1], Shader.TileMode.CLAMP));
      c.drawRoundRect(0, 0, 320, 320, 36, 36, p);
      c.translate(160, 160);
      p.setShader(
          new SweepGradient(
              0,
              0,
              new int[] {0xff19172c, 0xff494565, 0xff171528, 0xff0e1221, 0xff474965, 0xff19172c},
              null));
      c.drawCircle(0, 0, 126, p);
      p.setShader(null);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1);
      p.setColor(0x29fbfaff);
      for (int i = 60; i < 126; i += 6) c.drawCircle(0, 0, i, p);
      p.setStyle(Paint.Style.FILL);
      p.setColor(pair[1]);
      c.drawCircle(0, 0, 47, p);
      p.setColor(0xff111326);
      c.drawCircle(0, 0, 10, p);
    }
    c.restore();
  }
}
