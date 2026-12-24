package com.cards.launcher;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import java.util.*;

/** سولتير كلوندايك بنفس تصميم بطاقات اللانشر. الأكوام: 0 السحب، 1 المكشوف، 2-5 الأساس، 6-12 الأعمدة */
class SolitaireView extends View {
  static final String[] RANK = {"A","2","3","4","5","6","7","8","9","10","J","Q","K"};
  final MainActivity act;
  final HomeView h;
  final SharedPreferences sp;
  final List<Integer>[] piles = new ArrayList[13];
  final int[] down = new int[13];
  final ArrayList<String> history = new ArrayList<>();
  final Bitmap[] face = new Bitmap[53];
  final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
  int moves, score, secs, draw = 1;
  float cw, ch, gap, bar, sx, sy, dx, dy, ox, oy;
  int from = -1, at;
  boolean dragging, auto, running;
  final Runnable clock = new Runnable() {
    public void run() { if (!won() && moves > 0) secs++; invalidate(); postDelayed(this, 1000); }
  };

  SolitaireView(MainActivity a) {
    super(a);
    act = a; h = a.home;
    sp = a.getSharedPreferences("solitaire", 0);
    for (int i = 0; i < 13; i++) piles[i] = new ArrayList<>();
    String s = sp.getString("state", null);
    try {
      if (s == null) deal(); else {
        restore(s);
        secs = sp.getInt("secs", secs);
        for (String u : sp.getString("undo", "").split("\\|")) if (!u.isEmpty()) history.add(u);
      }
    } catch (RuntimeException e) { history.clear(); deal(); }
  }

  void start() { if (!running) { running = true; postDelayed(clock, 1000); } }
  void stop() { running = false; auto = false; removeCallbacks(clock); save(); }
  void save() { sp.edit().putString("state", snapshot()).putString("undo", String.join("|", history)).putInt("secs", secs).apply(); }

  String snapshot() {
    StringBuilder b = new StringBuilder();
    b.append(moves).append(' ').append(score).append(' ').append(secs).append(' ').append(draw);
    for (int i = 0; i < 13; i++) {
      b.append(';').append(down[i]);
      for (int c : piles[i]) b.append(',').append(c);
    }
    return b.toString();
  }
  void restore(String s) {
    String[] part = s.split(";"), n = part[0].split(" ");
    moves = Integer.parseInt(n[0]); score = Integer.parseInt(n[1]); secs = Integer.parseInt(n[2]); draw = Integer.parseInt(n[3]);
    for (int i = 0; i < 13; i++) {
      String[] v = part[i + 1].split(",");
      down[i] = Integer.parseInt(v[0]);
      piles[i].clear();
      for (int k = 1; k < v.length; k++) piles[i].add(Integer.parseInt(v[k]));
    }
  }

  void deal() {
    List<Integer> d = new ArrayList<>();
    for (int i = 0; i < 52; i++) d.add(i);
    Collections.shuffle(d);
    for (int i = 0; i < 13; i++) { piles[i].clear(); down[i] = 0; }
    for (int i = 0; i < 7; i++) {
      for (int k = 0; k <= i; k++) piles[6 + i].add(d.remove(d.size() - 1));
      down[6 + i] = i;
    }
    piles[0].addAll(d);
    moves = score = secs = 0;
    history.clear();
    auto = false;
    save();
  }

  // ───── القواعد ─────
  static boolean red(int c) { return c / 13 == 1 || c / 13 == 2; }
  int top(int p) { return piles[p].get(piles[p].size() - 1); }
  boolean fits(int c, int p, int count) {
    if (p >= 2 && p <= 5) return count == 1 && (piles[p].isEmpty() ? c % 13 == 0 : top(p) / 13 == c / 13 && c % 13 == top(p) % 13 + 1);
    if (p < 6) return false;
    return piles[p].isEmpty() ? c % 13 == 12 : red(top(p)) != red(c) && c % 13 == top(p) % 13 - 1;
  }
  boolean movable(int p, int i) {
    if (p == 0 || i < down[p] || i >= piles[p].size()) return false;
    if (p < 6) return i == piles[p].size() - 1;
    for (int k = i + 1; k < piles[p].size(); k++) {
      int a = piles[p].get(k - 1), b = piles[p].get(k);
      if (red(a) == red(b) || b % 13 != a % 13 - 1) return false;
    }
    return true;
  }
  void remember() { history.add(snapshot()); if (history.size() > 150) history.remove(0); }
  void move(int a, int i, int b) {
    remember();
    List<Integer> run = piles[a].subList(i, piles[a].size());
    piles[b].addAll(run);
    run.clear();
    if (b >= 2 && b <= 5) score += 10;
    else if (a == 1) score += 5;
    else if (a >= 2 && a <= 5) score = Math.max(0, score - 15);
    if (a >= 6 && down[a] > 0 && down[a] == piles[a].size()) { down[a]--; score += 5; }
    moves++;
    h.click();
    save();
    invalidate();
  }
  boolean autoMove(int a, int i) {
    int c = piles[a].get(i), count = piles[a].size() - i;
    for (int b = 2; b < 13; b++) {
      // لا ننقل الملك من عمود فارغ الأسفل إلى عمود فارغ آخر
      if (b == a || (b >= 6 && piles[b].isEmpty() && a >= 6 && i == 0) || (a >= 2 && a <= 5 && b <= 5)) continue;
      if (fits(c, b, count)) { move(a, i, b); return true; }
    }
    return false;
  }
  void stock() {
    if (piles[0].isEmpty() && piles[1].isEmpty()) return;
    remember();
    if (piles[0].isEmpty()) { Collections.reverse(piles[1]); piles[0].addAll(piles[1]); piles[1].clear(); }
    else for (int k = 0; k < draw && !piles[0].isEmpty(); k++) piles[1].add(piles[0].remove(piles[0].size() - 1));
    moves++;
    h.click();
    save();
  }
  boolean won() { return piles[2].size() + piles[3].size() + piles[4].size() + piles[5].size() == 52; }
  boolean canFinish() {
    if (!piles[0].isEmpty() || !piles[1].isEmpty() || won()) return false;
    for (int i = 6; i < 13; i++) if (down[i] > 0) return false;
    return true;
  }
  void finishStep() {
    if (!auto) return;
    for (int a = 6; a < 13; a++) for (int b = 2; b < 6; b++)
      if (!piles[a].isEmpty() && fits(top(a), b, 1)) {
        move(a, piles[a].size() - 1, b);
        postDelayed(this::finishStep, 90);
        return;
      }
    auto = false;
  }

  // ───── المواضع ─────
  @Override protected void onSizeChanged(int w, int height, int a, int b) {
    gap = w * .012f;
    cw = (w - gap * 8) / 7;
    ch = cw * 1.45f;
    bar = w * .13f;
    Arrays.fill(face, null);
  }
  float px(int p) {
    int col = p == 0 ? 6 : p == 1 ? 5 : p < 6 ? p - 2 : p - 6;
    return gap + col * (cw + gap);
  }
  float py(int p, int i) {
    float y = bar * 1.7f;
    if (p < 6) return y;
    y += ch + gap * 3;
    float total = 0, off = 0;
    for (int k = 0; k < piles[p].size() - 1; k++) {
      float s = k < down[p] ? ch * .15f : ch * .3f;
      total += s;
      if (k < i) off += s;
    }
    float room = getHeight() - bar - gap - ch - y;
    return y + (total > room && total > 0 ? off * room / total : off);
  }

  // ───── الرسم ─────
  Bitmap card(int c) {
    int n = c < 0 ? 52 : c;
    if (face[n] != null) return face[n];
    Bitmap b = Bitmap.createBitmap((int) cw, (int) ch, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(b);
    k.scale(cw / 200, ch / 290);
    Path edge = h.round(4, 4, 196, 286, 18);
    h.fill(k, edge, c < 0 ? HomeView.DARK : 0xFFFBF0D6);
    h.gold(k, edge, 7);
    if (c < 0) {
      h.gold(k, h.round(17, 17, 183, 273, 12), 3);
      for (int m = 0; m < 4; m++) {
        k.save();
        k.scale(m % 2 == 0 ? 1 : -1, m < 2 ? 1 : -1, 100, 145);
        h.gold(k, h.spiral(48, 52, 24, 1, 3.9f), 4);
        k.restore();
      }
      Path s = h.suit(0, 100, 140, 40);
      h.gold(k, s, 6);
    } else {
      int suit = c / 13, color = red(c) ? 0xFFA51E22 : HomeView.INK;
      h.text(k, RANK[c % 13], 55, 75, 72, color, true);
      h.fill(k, h.suit(suit, 150, 48, 23), color);
      if (c % 13 >= 10) {
        Path s = h.suit(suit, 100, 180, 58);
        h.fill(k, s, color);
        h.gold(k, s, 5);
        h.fill(k, h.circle(100, 186, 36), HomeView.IVORY);
        h.gold(k, h.circle(100, 186, 36), 5);
        h.text(k, RANK[c % 13], 100, 204, 52, color, true);
      } else {
        Path s = h.suit(suit, 100, 180, 52);
        h.fill(k, s, color);
        h.gold(k, s, 4);
      }
    }
    return face[n] = b;
  }

  void button(Canvas c, int i, String label) {
    float w = getWidth() / 4f, b = getHeight() - gap;
    Path q = h.round(i * w + gap, b - bar * .85f, (i + 1) * w - gap, b, bar * .3f);
    h.fill(c, q, HomeView.DARK);
    h.gold(c, q, 3);
    h.text(c, label, (i + .5f) * w, b - bar * .3f, bar * .3f, HomeView.IVORY, true);
  }

  @Override protected void onDraw(Canvas c) {
    c.drawColor(0xFF0E3B2C);
    h.text(c, "النقاط " + score + "  ·  الحركات " + moves + "  ·  " + secs / 60 + ":" + String.format(Locale.US, "%02d", secs % 60),
        getWidth() / 2f, bar, bar * .34f, HomeView.IVORY, true);
    for (int p = 0; p < 13; p++) {
      float x = px(p), y = py(p, 0);
      h.stroke(c, h.round(x, y, x + cw, y + ch, cw * .1f), 0x66C89B3C, 3);
      if (p >= 2 && p <= 5) h.text(c, "A", x + cw / 2, y + ch * .62f, cw * .5f, 0x66C89B3C, true);
      if (p == 0 && piles[0].isEmpty()) h.text(c, "↻", x + cw / 2, y + ch * .65f, cw * .7f, HomeView.GOLD, true);
      int n = piles[p].size() - (dragging && p == from ? piles[p].size() - at : 0);
      for (int i = p < 6 ? Math.max(0, n - 1) : 0; i < n; i++)
        c.drawBitmap(card(p == 0 || i < down[p] ? -1 : piles[p].get(i)), x, py(p, i), bp);
    }
    if (dragging) for (int i = at; i < piles[from].size(); i++)
      c.drawBitmap(card(piles[from].get(i)), dx - ox, dy - oy + (i - at) * ch * .3f, bp);
    button(c, 0, "خروج");
    button(c, 1, "تراجع");
    button(c, 2, canFinish() ? "إكمال ✓" : "سحب " + draw);
    button(c, 3, "لعبة جديدة");
    if (won()) {
      long t = System.currentTimeMillis();
      for (int i = 0; i < 40; i++)
        h.fill(c, h.suit(i % 4, (i * 137) % getWidth(), (t / (4 + i % 5) + i * 211) % getHeight(), gap * 2), HomeView.GOLD);
      h.text(c, "🎉 مبروك! فزت", getWidth() / 2f, getHeight() * .55f, bar * .7f, Color.WHITE, true);
      if (running) postInvalidateOnAnimation();
    }
  }

  // ───── اللمس ─────
  @Override public boolean onTouchEvent(MotionEvent e) {
    float x = e.getX(), y = e.getY();
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      auto = false;
      from = -1; dragging = false; sx = x; sy = y;
      for (int p = 1; p < 13; p++)
        for (int i = piles[p].size() - 1; i >= 0; i--) {
          float l = px(p), t = py(p, i);
          if (x >= l && x <= l + cw && y >= t && y <= t + ch) {
            if (movable(p, i)) { from = p; at = i; ox = x - l; oy = y - t; }
            p = 13;
            break;
          }
        }
    } else if (action == MotionEvent.ACTION_MOVE) {
      if (from >= 0 && Math.hypot(x - sx, y - sy) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) dragging = true;
      dx = x; dy = y;
    } else if (action == MotionEvent.ACTION_UP) {
      if (dragging) {
        float cx = x - ox + cw / 2, cy = y - oy + ch / 2;
        for (int p = 2; p < 13; p++) {
          float l = px(p), t = py(p, Math.max(0, piles[p].size() - 1));
          if (p != from && cx >= l - gap && cx <= l + cw + gap && cy >= t - ch * .3f && cy <= t + ch * 1.5f
              && fits(piles[from].get(at), p, piles[from].size() - at)) { move(from, at, p); break; }
        }
      } else if (y > getHeight() - bar) press((int) (x * 4 / getWidth()));
      else if (x >= px(0) && x <= px(0) + cw && y >= py(0, 0) && y <= py(0, 0) + ch) stock();
      else if (from >= 0) autoMove(from, at);
      from = -1; dragging = false;
    } else { from = -1; dragging = false; }
    invalidate();
    return true;
  }

  void press(int i) {
    if (i == 0) act.closeSolitaire();
    else if (i == 1) {
      if (!history.isEmpty()) { int now = secs; restore(history.remove(history.size() - 1)); secs = now; save(); }
    } else if (i == 2) {
      if (canFinish()) { auto = true; finishStep(); }
      else act.choose("طريقة السحب (تبدأ لعبة جديدة)", new String[]{"ورقة واحدة (أسهل)", "ثلاث ورقات (محترف)"}, v -> { draw = v == 0 ? 1 : 3; deal(); invalidate(); });
    } else act.choose("بدء لعبة جديدة؟", new String[]{"نعم، وزّع من جديد", "لا، أكمل اللعب"}, v -> { if (v == 0) { deal(); invalidate(); } });
  }
}
