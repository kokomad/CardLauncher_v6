package com.cards.launcher;

import android.animation.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.util.LruCache;
import android.view.*;
import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;

/** الشاشة الرئيسية. الإحداثيات على لوحة عرضها 941 كما في صورة التصميم. */
class HomeView extends View {
  static final float BW = 941, BH = 1590;
  static final int GOLD = 0xFFC89B3C, DARK = 0xFF17110B, IVORY = 0xFFFAEFD8, INK = 0xFF21180E;
  static final String[] DAYS = {"الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"};
  static final String[] MONTHS = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
  static final String[] HIJRI = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
  static final String[] DOCK = {"الهاتف", "الرسائل", "التطبيقات", "الكاميرا", "الإنترنت"};
  static final String[][] TOOLS = {{"البحث", "في التطبيقات"}, {"الثيمات", "والخلفيات"}, {"حزم", "الأيقونات"},
      {"الإيماءات", ""}, {"قفل التطبيقات", "وإخفاؤها"}, {"النسخ", "والاستعادة"}, {"الإعدادات", ""}};

  final MainActivity act;
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final LruCache<String, Bitmap> cards = new LruCache<>(14);
  float scale = 1, left, high = BH, extra;
  float pos, sx, sy, startPos;
  boolean dragging, vertical, held;
  long lastTap;
  ValueAnimator anim;
  Bitmap wall;
  String wallUri;

  final Runnable hold;

  HomeView(MainActivity a) {
    super(a);
    act = a;
    hold = () -> {
      held = true;
      float x = vx(sx), y = vy(sy);
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
      int d = dockAt(x, y);
      if (d >= 0) act.pickDock(d);
      else if (inCenter(x, y) && !act.apps.isEmpty()) act.menu(act.apps.get(index()));
      else act.settings();
    };
  }

  int count() { return act.apps.size(); }
  int index() { return count() == 0 ? 0 : Math.floorMod(Math.round(pos), count()); }
  void cancelHold() { removeCallbacks(hold); }
  void reload(int at) {
    if (anim != null) anim.cancel();
    pos = at;
    cards.evictAll();
    loadWall();
    invalidate();
  }

  void loadWall() {
    String u = act.prefs.getString("wall", null);
    if (u != null && u.equals(wallUri)) return;
    wallUri = u;
    wall = u == null ? null : decode(u, 1080);
  }

  Bitmap decode(String uri, int target) {
    try {
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      try (java.io.InputStream in = act.getContentResolver().openInputStream(Uri.parse(uri))) {
        BitmapFactory.decodeStream(in, null, o);
      }
      o.inSampleSize = 1;
      while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= target) o.inSampleSize *= 2;
      o.inJustDecodeBounds = false;
      try (java.io.InputStream in = act.getContentResolver().openInputStream(Uri.parse(uri))) {
        return BitmapFactory.decodeStream(in, null, o);
      }
    } catch (Exception | OutOfMemoryError e) { return null; }
  }

  @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
    scale = Math.min(w / BW, h / BH);
    left = (w - BW * scale) / 2;
    high = h / scale;
    extra = Math.max(0, high - BH);
  }

  float vx(float x) { return (x - left) / scale; }
  float vy(float y) { return y / scale; }
  // مواضع الأقسام تتوزع على طول الشاشة
  float cardY() { return extra * .3f; }
  float searchY() { return 850 + extra * .5f; }
  float dockY() { return 1000 + extra * .65f; }
  float dotsY() { return 1228 + extra * .75f; }
  float toolsY() { return 1255 + extra; }

  // ───────── أدوات الرسم ─────────
  void fill(Canvas c, Path q, int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(q, p); }
  void stroke(Canvas c, Path q, int color, float w) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(color); c.drawPath(q, p); p.setStyle(Paint.Style.FILL);
  }
  void gold(Canvas c, Path q, float w) {
    p.setShader(new LinearGradient(0, 0, 160, 120,
        new int[]{0xFF8F6A22, 0xFFFBE29A, 0xFFB4852F}, null, Shader.TileMode.MIRROR));
    stroke(c, q, Color.WHITE, w);
    p.setShader(null);
  }
  Path round(float l, float t, float r, float b, float rad) {
    Path q = new Path();
    q.addRoundRect(new RectF(l, t, r, b), rad, rad, Path.Direction.CW);
    return q;
  }
  Path circle(float x, float y, float r) { Path q = new Path(); q.addCircle(x, y, r, Path.Direction.CW); return q; }
  void panel(Canvas c, float l, float t, float r, float b, float rad, int top, int bottom) {
    Path q = round(l, t, r, b, rad);
    p.setShadowLayer(16, 0, 8, 0x66000000);
    fill(c, q, bottom);
    p.clearShadowLayer();
    p.setShader(new LinearGradient(0, t, 0, b, top, bottom, Shader.TileMode.CLAMP));
    c.drawPath(q, p);
    p.setShader(null);
    gold(c, q, 5);
    gold(c, round(l + 9, t + 9, r - 9, b - 9, Math.max(4, rad - 8)), 1.5f);
  }
  void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
    p.setColor(color); p.setTextSize(size); p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    c.drawText(s, x, y, p);
  }
  void drawIcon(Canvas c, Drawable d, float x, float y, float r) {
    d.setBounds((int) (x - r), (int) (y - r), (int) (x + r), (int) (y + r));
    d.draw(c);
  }

  Path spiral(float x, float y, float r, int dir, float start) {
    Path q = new Path();
    for (int i = 0; i <= 36; i++) {
      double a = start + dir * i * .3;
      float d = r * (1 - i / 42f), px = x + (float) Math.cos(a) * d, py = y + (float) Math.sin(a) * d;
      if (i == 0) q.moveTo(px, py); else q.lineTo(px, py);
    }
    return q;
  }

  // 0 بستوني، 1 قلب، 2 ديناري، 3 سباتي
  Path suit(int s, float x, float y, float r) {
    Path q = new Path();
    if (s == 0) {
      q.moveTo(x, y - r * 1.35f);
      q.cubicTo(x + r * .5f, y - r * .7f, x + r * 1.45f, y - r * .3f, x + r * 1.2f, y + r * .5f);
      q.cubicTo(x + r, y + r * 1.1f, x + r * .4f, y + r, x + r * .12f, y + r * .7f);
      q.lineTo(x + r * .55f, y + r * 1.4f); q.lineTo(x - r * .55f, y + r * 1.4f); q.lineTo(x - r * .12f, y + r * .7f);
      q.cubicTo(x - r * .4f, y + r, x - r, y + r * 1.1f, x - r * 1.2f, y + r * .5f);
      q.cubicTo(x - r * 1.45f, y - r * .3f, x - r * .5f, y - r * .7f, x, y - r * 1.35f);
    } else if (s == 1) {
      q.moveTo(x, y + r * 1.3f);
      q.cubicTo(x - r * 2.1f, y - r * .1f, x - r * .8f, y - r * 1.8f, x, y - r * .6f);
      q.cubicTo(x + r * .8f, y - r * 1.8f, x + r * 2.1f, y - r * .1f, x, y + r * 1.3f);
    } else if (s == 2) {
      q.moveTo(x, y - r * 1.45f); q.lineTo(x + r * 1.15f, y); q.lineTo(x, y + r * 1.45f); q.lineTo(x - r * 1.15f, y);
    } else {
      q.addCircle(x, y - r * .6f, r * .68f, Path.Direction.CW);
      for (int side = -1; side <= 1; side += 2)
        q.op(circle(x + side * r * .7f, y + r * .35f, r * .68f), Path.Op.UNION);
      Path stem = new Path();
      stem.moveTo(x, y - r * .2f); stem.lineTo(x + r * .55f, y + r * 1.4f); stem.lineTo(x - r * .55f, y + r * 1.4f); stem.close();
      q.op(stem, Path.Op.UNION);
    }
    q.close();
    return q;
  }

  // ───────── الخلفية والزخرفة ─────────
  void background(Canvas c) {
    int theme = act.prefs.getInt("theme", 0);
    float w = getWidth() / scale, l = -left / scale;
    if (wall != null) {
      float k = Math.max(w / wall.getWidth(), high / wall.getHeight());
      float pw = wall.getWidth() * k / 2, ph = wall.getHeight() * k / 2;
      c.drawBitmap(wall, null, new RectF(BW / 2 - pw, high / 2 - ph, BW / 2 + pw, high / 2 + ph), p);
    } else {
      int[][] colors = {{0xFFFDF4DF, 0xFFF1DFBC}, {0xFF34291D, 0xFF0F0B07}, {0xFF1F6B52, 0xFF07251C}};
      p.setShader(new LinearGradient(0, 0, 0, high, colors[theme][0], colors[theme][1], Shader.TileMode.CLAMP));
      c.drawRect(l, 0, l + w, high, p);
      p.setShader(null);
    }
    for (int side = 0; side < 2; side++) {
      c.save();
      if (side == 1) c.scale(-1, 1, BW / 2, 0);
      // زاوية علوية وسفلية داكنة بحواف ذهبية
      Path top = new Path();
      top.moveTo(l, 0); top.lineTo(330, 0);
      top.cubicTo(250, 12, 120, 20, 70, 60); top.cubicTo(25, 100, 30, 170, l, 230); top.close();
      fill(c, top, DARK);
      gold(c, top, 7);
      Path bottom = new Path();
      bottom.moveTo(l, high); bottom.lineTo(440, high);
      bottom.cubicTo(360, high - 25, 250, high - 40, 150, high - 62);
      bottom.cubicTo(60, high - 90, 45, high - 190, l, high - 250); bottom.close();
      fill(c, bottom, DARK);
      gold(c, bottom, 7);
      gold(c, spiral(48, 345 + cardY(), 34, 1, 1.5f), 5);
      gold(c, spiral(75, 68, 26, -1, 0), 4);
      gold(c, spiral(70, high - 110, 30, 1, 0), 5);
      Path vine = new Path();
      vine.moveTo(14, 250); vine.cubicTo(60, 330, -10, 390, 26, 470 + cardY());
      vine.moveTo(345, 40); vine.quadTo(400, 75, 450, 45);
      vine.moveTo(350, high - 40); vine.quadTo(405, high - 80, 450, high - 48);
      gold(c, vine, 4);
      c.restore();
    }
    for (float y : new float[]{46, high - 62}) {
      Path s = suit(0, BW / 2, y, 27);
      fill(c, s, DARK);
      gold(c, s, 5);
    }
  }

  // ───────── التاريخ والطقس ─────────
  void header(Canvas c) {
    panel(c, 65, 80, 876, 248, 44, 0xFFFFF7E4, 0xFFF4E1BC);
    Path sep = new Path();
    sep.moveTo(430, 108); sep.lineTo(430, 222);
    gold(c, sep, 3);
    LocalDate d = LocalDate.now();
    HijrahDate h = HijrahDate.from(d);
    text(c, DAYS[d.getDayOfWeek().getValue() - 1] + "، " + d.getDayOfMonth() + " " + MONTHS[d.getMonthValue() - 1]
        + " " + d.getYear(), 620, 155, 31, INK, true);
    text(c, h.get(ChronoField.DAY_OF_MONTH) + " " + HIJRI[h.get(ChronoField.MONTH_OF_YEAR) - 1] + " "
        + h.get(ChronoField.YEAR) + " هـ", 630, 203, 26, 0xFF5C4522, false);
    // رمز التقويم
    fill(c, round(815, 135, 858, 180, 6), INK);
    p.setColor(IVORY);
    for (int i = 0; i < 6; i++) c.drawRect(822 + i % 3 * 11, 152 + i / 3 * 11, 828 + i % 3 * 11, 158 + i / 3 * 11, p);

    boolean has = act.prefs.contains("temp");
    int code = act.prefs.getInt("code", 0);
    if (code <= 2) {
      p.setColor(0xFFF7B718);
      c.drawCircle(185, 145, 30, p);
      for (int i = 0; i < 8; i++) {
        double a = i * Math.PI / 4;
        c.drawCircle(185 + (float) Math.cos(a) * 45, 145 + (float) Math.sin(a) * 45, 5, p);
      }
    }
    if (code >= 1) {
      Path cloud = circle(148, 185, 25);
      cloud.op(circle(180, 170, 36), Path.Op.UNION);
      cloud.op(round(125, 175, 235, 215, 20), Path.Op.UNION);
      p.setShadowLayer(8, 0, 4, 0x55000000);
      fill(c, cloud, code >= 51 ? 0xFFB9C2D0 : 0xFFF5F6FA);
      p.clearShadowLayer();
      if (code >= 51) {
        p.setColor(0xFF2F7DE0);
        for (int i = 0; i < 3; i++) c.drawCircle(150 + i * 30, 228, 5, p);
      }
    }
    text(c, has ? act.prefs.getInt("temp", 0) + "°C" : "--°C", 325, 172, 68, INK, true);
    String state = !has ? "اضغط للتحديث" : code == 0 ? "صافٍ" : code <= 2 ? "غائم جزئياً" : code == 3 ? "غائم"
        : code <= 48 ? "ضباب" : code >= 71 && code <= 77 || code == 85 || code == 86 ? "ثلوج" : code >= 95 ? "عاصفة رعدية" : "ماطر";
    text(c, state + " · " + act.prefs.getString("city", "عمّان"), 312, 217, 24, INK, false);
  }

  // ───────── البطاقات ─────────
  Bitmap card(int i, boolean front) {
    ResolveInfo app = act.apps.get(i);
    String key = act.key(app) + front;
    Bitmap b = cards.get(key);
    if (b != null) return b;
    b = Bitmap.createBitmap(340, 475, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Path edge = round(5, 5, 335, 470, 26);
    fill(c, edge, front ? 0xFFFBF0D6 : DARK);
    String img = act.prefs.getString("img:" + act.pkg(app), null);
    Bitmap pic = img == null ? null : decode(img, 500);
    if (pic != null) {
      c.save();
      c.clipPath(edge);
      float k = Math.max(340f / pic.getWidth(), 475f / pic.getHeight());
      float pw = pic.getWidth() * k / 2, ph = pic.getHeight() * k / 2;
      c.drawBitmap(pic, null, new RectF(170 - pw, 237 - ph, 170 + pw, 237 + ph), p);
      c.restore();
      pic.recycle();
    }
    gold(c, edge, 9);
    gold(c, round(20, 20, 320, 455, 18), 2.5f);
    for (int n = 0; n < 4; n++) {
      c.save();
      c.scale(n % 2 == 0 ? 1 : -1, n < 2 ? 1 : -1, 170, 237.5f);
      gold(c, spiral(50, 50, 22, 1, 3.9f), 3.5f);
      Path curl = new Path();
      curl.moveTo(34, 135); curl.quadTo(28, 55, 45, 37); curl.quadTo(65, 26, 135, 33);
      gold(c, curl, 3);
      c.restore();
    }
    String label = act.name(app);
    if (label.length() > 16) label = label.substring(0, 15) + "…";
    if (pic == null) {
      if (front) {
        Path s = suit(act.prefs.getInt("suit:" + act.pkg(app), 0), 170, 200, 103);
        p.setShadowLayer(14, 0, 8, 0x77000000);
        fill(c, s, DARK);
        p.clearShadowLayer();
        gold(c, s, 8);
        fill(c, circle(170, 208, 68), IVORY);
        drawIcon(c, act.icon(app), 170, 208, 58);
        gold(c, circle(170, 208, 68), 7);
      } else drawIcon(c, act.icon(app), 170, 190, 85);
    } else fill(c, round(45, 375, 295, 437, 20), front ? 0xE6FBF0D6 : 0xCC17110B);
    text(c, label, 170, 418, front ? 42 : 48, front ? INK : IVORY, true);
    cards.put(key, b);
    return b;
  }

  float mix(float[] v, float a) {
    int i = Math.min((int) a, v.length - 2);
    return v[i] + (v[i + 1] - v[i]) * Math.min(1, a - i);
  }

  void carousel(Canvas c) {
    float oy = cardY();
    // المنصة
    for (int i = 0; i < 2; i++) {
      RectF r = new RectF(58 + i * 45, 718 + oy - i * 16, 883 - i * 45, 832 + oy - i * 28);
      Path oval = new Path();
      oval.addOval(r, Path.Direction.CW);
      fill(c, oval, i == 0 ? DARK : 0xFFF0D79E);
      gold(c, oval, 8);
    }
    int n = count();
    if (n == 0) { text(c, "لا توجد تطبيقات ظاهرة", BW / 2, 500 + oy, 42, GOLD, true); return; }
    int base = Math.round(pos), span = Math.min(2, (n - 1) / 2);
    // الأبعد أولاً ثم الأقرب
    for (int dist = span + 1; dist >= 0; dist--)
      for (int side = -1; side <= 1; side += 2) {
        if (dist == 0 && side == 1) continue;
        int k = base + side * dist;
        float o = k - pos, a = Math.abs(o);
        if (a > span + .5f || n == 1 && k != base) continue;
        float cx = BW / 2 + Math.signum(o) * mix(new float[]{0, 240, 375}, a);
        float w = mix(new float[]{340, 190, 135}, a), tall = mix(new float[]{475, 395, 310}, a);
        float cy = mix(new float[]{532, 542, 550}, a) + oy;
        float tilt = Math.min(1, a) * tall * .06f * Math.signum(o);
        float l = cx - w / 2, r = cx + w / 2, t = cy - tall / 2, b = cy + tall / 2;
        // منظور: الطرف الخارجي أقصر
        float[] src = {0, 0, 340, 0, 340, 475, 0, 475};
        float[] dst = {l, t - Math.min(0, tilt), r, t + Math.max(0, tilt), r, b - Math.max(0, tilt), l, b + Math.min(0, tilt)};
        Matrix m = new Matrix();
        m.setPolyToPoly(src, 0, dst, 0, 4);
        c.drawBitmap(card(Math.floorMod(k, n), a < .5f), m, p);
      }
  }

  // ───────── البحث والأشرطة ─────────
  void magnifier(Canvas c, float x, float y, float r, int color) {
    Path q = circle(x - r * .2f, y - r * .2f, r * .6f);
    q.moveTo(x + r * .25f, y + r * .25f); q.lineTo(x + r * .85f, y + r * .85f);
    stroke(c, q, color, r * .24f);
  }

  void search(Canvas c) {
    float t = searchY();
    panel(c, 45, t, 896, t + 104, 52, 0xFFFFF7E4, 0xFFF4E1BC);
    magnifier(c, 123, t + 52, 30, 0xFF5A3D10);
    text(c, "البحث في التطبيقات...", 640, t + 63, 31, 0xFF6B5130, false);
    fill(c, round(819, t + 24, 841, t + 62, 11), 0xFF7A5718);
    Path mic = new Path();
    mic.addArc(new RectF(811, t + 32, 849, t + 72), 0, 180);
    mic.moveTo(830, t + 72); mic.lineTo(830, t + 82);
    stroke(c, mic, 0xFF7A5718, 5);
  }

  void dock(Canvas c) {
    float t = dockY();
    for (int i = 0; i < 5; i++) {
      float x = 117 + i * 176.7f;
      panel(c, x - 68, t, x + 68, t + 136, 32, 0xFF33281B, DARK);
      if (i == 2) {
        int[] colors = {0xFFE8453C, 0xFF5CBF3A, 0xFF2F7DE0, 0xFFF6B81C};
        for (int k = 0; k < 4; k++) {
          float qx = x - 41 + k % 2 * 45, qy = t + 27 + k / 2 * 45;
          fill(c, round(qx, qy, qx + 37, qy + 37, 8), colors[k]);
        }
      } else {
        Drawable d = dockIcon(i);
        if (d != null) drawIcon(c, d, x, t + 68, 48); else text(c, "+", x, t + 90, 70, GOLD, false);
      }
      fill(c, round(x - 72, t + 148, x + 72, t + 188, 20), 0xD9FAEFD8);
      text(c, DOCK[i], x, t + 178, 29, INK, true);
    }
  }

  Drawable dockIcon(int i) {
    String target = act.dockPkg(i);
    if (target.isEmpty()) return null;
    Drawable d = act.icons.get("dock:" + target);
    if (d != null) return d;
    Intent in = act.getPackageManager().getLaunchIntentForPackage(target);
    if (in != null && in.getComponent() != null)
      for (ResolveInfo r : act.apps)
        if (act.key(r).equals(target + "/" + in.getComponent().getClassName())) d = act.icon(r);
    if (d == null) try { d = act.getPackageManager().getApplicationIcon(target); }
    catch (PackageManager.NameNotFoundException e) { return null; }
    act.icons.put("dock:" + target, d);
    return d;
  }

  void dots(Canvas c) {
    float y = dotsY();
    Path q = new Path();
    q.moveTo(40, y); q.lineTo(370, y); q.moveTo(571, y); q.lineTo(901, y);
    gold(c, q, 3);
    // موضع البطاقة ضمن القائمة
    int active = count() < 2 ? 0 : Math.min(2, index() * 3 / count());
    for (int i = 0; i < 3; i++) {
      p.setColor(i == active ? GOLD : 0xFF7A6448);
      c.drawCircle(420 + i * 50, y, i == active ? 14 : 8, p);
    }
  }

  void toolIcon(Canvas c, int i, float x, float y) {
    final int g = 0xFFF3CE6E;
    Path q = new Path();
    if (i == 0) { magnifier(c, x, y, 23, g); return; }
    if (i == 1) {
      fill(c, circle(x, y, 23), g);
      p.setColor(DARK);
      for (float[] d : new float[][]{{-11, -7}, {3, -13}, {13, -1}, {-9, 9}}) c.drawCircle(x + d[0], y + d[1], 4.5f, p);
      c.drawCircle(x + 9, y + 14, 8, p);
    } else if (i == 2) {
      q.moveTo(x, y - 25); q.lineTo(x + 23, y - 12); q.lineTo(x + 23, y + 13); q.lineTo(x, y + 26);
      q.lineTo(x - 23, y + 13); q.lineTo(x - 23, y - 12); q.close();
      fill(c, q, g);
      Path e = new Path();
      e.moveTo(x - 23, y - 12); e.lineTo(x, y + 1); e.lineTo(x + 23, y - 12); e.moveTo(x, y + 1); e.lineTo(x, y + 26);
      stroke(c, e, DARK, 3);
    } else if (i == 3) {
      stroke(c, circle(x - 3, y - 11, 13), g, 4);
      fill(c, round(x - 8, y - 15, x + 3, y + 14, 5), g);
      fill(c, round(x - 14, y + 1, x + 19, y + 27, 10), g);
    } else if (i == 4) {
      q.addArc(new RectF(x - 13, y - 25, x + 13, y + 3), 180, 180);
      q.moveTo(x - 13, y - 11); q.lineTo(x - 13, y - 1); q.moveTo(x + 13, y - 11); q.lineTo(x + 13, y - 1);
      stroke(c, q, g, 6);
      fill(c, round(x - 20, y - 3, x + 20, y + 25, 6), g);
      p.setColor(DARK); c.drawCircle(x, y + 10, 5, p);
    } else if (i == 5) {
      q.addArc(new RectF(x - 21, y - 21, x + 21, y + 21), 210, 310);
      q.moveTo(x, y - 11); q.lineTo(x, y + 1); q.lineTo(x + 10, y + 7);
      q.moveTo(x - 27, y - 17); q.lineTo(x - 18, y - 10); q.lineTo(x - 11, y - 19);
      stroke(c, q, g, 5);
    } else {
      for (int k = 0; k < 8; k++) {
        c.save(); c.rotate(k * 45, x, y);
        fill(c, round(x - 5, y - 26, x + 5, y - 12, 3), g);
        c.restore();
      }
      stroke(c, circle(x, y, 13), g, 10);
    }
  }

  void tools(Canvas c) {
    float t = toolsY();
    panel(c, 30, t, 911, t + 198, 48, 0xFFFFF7E4, 0xFFF4E1BC);
    for (int i = 0; i < 7; i++) {
      float x = 101 + i * 123.2f;
      fill(c, circle(x, t + 62, 43), DARK);
      gold(c, circle(x, t + 62, 43), 4);
      toolIcon(c, i, x, t + 62);
      text(c, TOOLS[i][0], x, t + 138, 19, INK, true);
      text(c, TOOLS[i][1], x, t + 165, 19, INK, true);
      if (i > 0) {
        Path sep = new Path();
        sep.moveTo(x - 61.6f, t + 26); sep.lineTo(x - 61.6f, t + 170);
        gold(c, sep, 2);
      }
    }
  }

  @Override protected void onDraw(Canvas c) {
    c.save();
    c.translate(left, 0);
    c.scale(scale, scale);
    background(c);
    header(c);
    carousel(c);
    search(c);
    dock(c);
    dots(c);
    tools(c);
    Path game = round(655, 10, 895, 72, 31);
    fill(c, game, DARK);
    gold(c, game, 4);
    text(c, "♠ سولتير", 775, 52, 31, IVORY, true);
    c.restore();
  }

  // ───────── اللمس ─────────
  int dockAt(float x, float y) {
    if (y < dockY() || y > dockY() + 190) return -1;
    return Math.max(0, Math.min(4, (int) ((x - 29) / 176.7f)));
  }
  boolean inCards(float y) { return y > 270 + cardY() && y < 800 + cardY(); }
  boolean inCenter(float x, float y) { return inCards(y) && Math.abs(x - BW / 2) < 170; }

  void glide(float to) {
    if (anim != null) anim.cancel();
    anim = ValueAnimator.ofFloat(pos, to).setDuration(260);
    anim.addUpdateListener(v -> { pos = (float) v.getAnimatedValue(); invalidate(); });
    anim.start();
  }

  void click() {
    if (act.prefs.getBoolean("sound", true))
      ((AudioManager) act.getSystemService(android.content.Context.AUDIO_SERVICE)).playSoundEffect(AudioManager.FX_KEY_CLICK, 1f);
  }

  @Override public boolean onTouchEvent(MotionEvent e) {
    float x = vx(e.getX()), y = vy(e.getY());
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        if (anim != null) anim.cancel();
        sx = e.getX(); sy = e.getY(); startPos = pos; dragging = vertical = held = false;
        postDelayed(hold, 550);
        break;
      case MotionEvent.ACTION_MOVE: {
        float mx = e.getX() - sx, my = e.getY() - sy;
        if (held) break;
        if (!dragging && !vertical && Math.hypot(mx, my) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
          cancelHold();
          if (Math.abs(mx) > Math.abs(my) && inCards(vy(sy))) dragging = true; else vertical = true;
        }
        if (dragging && count() > 1) { pos = startPos - mx / scale / 240; invalidate(); }
        break;
      }
      case MotionEvent.ACTION_UP:
        cancelHold();
        if (held) break;
        if (dragging) { click(); glide(Math.round(pos)); }
        else if (vertical) {
          float my = (e.getY() - sy) / scale;
          if (my > 150) act.gesture(0);
          else if (my < -150 && inCards(vy(sy)) && count() > 0) act.launch(act.apps.get(index()));
          glide(Math.round(pos));
        } else tap(x, y);
        break;
      case MotionEvent.ACTION_CANCEL:
        cancelHold();
        glide(Math.round(pos));
        break;
    }
    return true;
  }

  void tap(float x, float y) {
    glide(Math.round(pos));
    int d = dockAt(x, y);
    if (y < 76 && x > 645) { click(); act.openSolitaire(); }
    else if (y > 80 && y < 248) {
      if (x > 430) act.open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR));
      else if (act.prefs.contains("temp")) act.pickCity();
      else act.fetchWeather(true);
    } else if (inCards(y) && count() > 0) {
      click();
      if (inCenter(x, y)) act.launch(act.apps.get(index()));
      else if (count() > 1) glide(Math.round(pos) + (x > BW / 2 ? 1 : -1) * (Math.abs(x - BW / 2) > 310 && count() >= 5 ? 2 : 1));
    } else if (y > searchY() && y < searchY() + 104) {
      click();
      if (x > 770) act.voice(); else act.drawer("");
    } else if (d >= 0) { click(); act.openDock(d); }
    else if (y > toolsY() && y < toolsY() + 198) {
      click();
      act.tool(Math.max(0, Math.min(6, (int) ((x - 40) / 123.2f))));
    } else if (System.currentTimeMillis() - lastTap < 300) { lastTap = 0; act.gesture(1); }
    else lastTap = System.currentTimeMillis();
  }
}
