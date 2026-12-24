package com.cards.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
  static final String DEVELOPER = "خضر أبو صالحه\nmankhader@gmail.com";
  static final int PICK_CARD = 1, VOICE = 2, BACKUP = 3, RESTORE = 4, UNLOCK = 5, PICK_WALL = 6;

  final List<ResolveInfo> apps = new ArrayList<>();
  final Map<String, String> labels = new HashMap<>();
  final Map<String, Drawable> icons = new HashMap<>();
  final Map<String, String> packMap = new HashMap<>();
  Resources packRes;
  SharedPreferences prefs;
  HomeView home;
  Runnable afterUnlock;
  boolean fetching;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("deck", 0);
    getWindow().setStatusBarColor(0xFF1A130C);
    getWindow().setNavigationBarColor(0xFF1A130C);
    home = new HomeView(this);
    setContentView(home);
  }

  @Override protected void onResume() { super.onResume(); load(); fetchWeather(false); }
  @Override protected void onPause() {
    super.onPause();
    home.cancelHold();
    if (!apps.isEmpty()) prefs.edit().putString("current", key(apps.get(home.index()))).apply();
  }
  @Override public void onBackPressed() { if (game != null) closeSolitaire(); }
  @Override protected void onNewIntent(Intent in) { super.onNewIntent(in); if (game != null) closeSolitaire(); }
  @Override protected void onStop() { super.onStop(); if (game != null) game.stop(); }
  @Override protected void onStart() { super.onStart(); if (game != null) game.start(); }

  // ───────── سولتير ─────────
  SolitaireView game;
  void openSolitaire() {
    game = new SolitaireView(this);
    setContentView(game);
    game.start();
  }
  void closeSolitaire() {
    game.stop();
    game = null;
    setContentView(home);
  }

  // ───────── التطبيقات ─────────
  String pkg(ResolveInfo r) { return r.activityInfo.packageName; }
  String key(ResolveInfo r) { return pkg(r) + "/" + r.activityInfo.name; }
  String name(ResolveInfo r) {
    String custom = prefs.getString("name:" + pkg(r), null);
    if (custom != null && !custom.isEmpty()) return custom;
    String label = labels.get(key(r));
    if (label == null) { label = r.loadLabel(getPackageManager()).toString(); labels.put(key(r), label); }
    return label;
  }

  List<ResolveInfo> allApps() {
    List<ResolveInfo> list = new ArrayList<>(getPackageManager().queryIntentActivities(
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
    for (int i = list.size() - 1; i >= 0; i--) if (pkg(list.get(i)).equals(getPackageName())) list.remove(i);
    Collections.sort(list, (a, b) -> name(a).compareToIgnoreCase(name(b)));
    return list;
  }

  void load() {
    String current = apps.isEmpty() ? prefs.getString("current", "") : key(apps.get(home.index()));
    labels.clear();
    icons.clear();
    loadIconPack();
    apps.clear();
    for (ResolveInfo r : allApps()) if (!prefs.getBoolean("hide:" + pkg(r), false)) apps.add(r);
    int at = 0;
    for (int i = 0; i < apps.size(); i++) if (key(apps.get(i)).equals(current)) at = i;
    home.reload(at);
  }

  Drawable icon(ResolveInfo r) {
    String k = key(r);
    Drawable d = icons.get(k);
    if (d != null) return d;
    String res = packMap.get("ComponentInfo{" + k + "}");
    if (res != null && packRes != null) {
      int id = packRes.getIdentifier(res, "drawable", prefs.getString("pack", ""));
      if (id != 0) try { d = packRes.getDrawable(id, null); } catch (Resources.NotFoundException ignored) {}
    }
    if (d == null) d = r.loadIcon(getPackageManager());
    icons.put(k, d);
    return d;
  }

  boolean open(Intent in) {
    try { startActivity(in); return true; }
    catch (ActivityNotFoundException | SecurityException e) { toast("تعذّر الفتح"); return false; }
  }
  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

  void launch(ResolveInfo r) {
    Intent in = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(pkg(r), r.activityInfo.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    guard(pkg(r), () -> open(in));
  }

  // قفل التطبيق بقفل شاشة الهاتف (يعمل عند الفتح من اللانشر فقط)
  void guard(String p, Runnable run) {
    if (!prefs.getBoolean("lock:" + p, false)) run.run(); else confirm(run);
  }
  void confirm(Runnable run) {
    KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
    Intent in = k.createConfirmDeviceCredentialIntent("تطبيق مقفل", "أكّد هويتك للمتابعة");
    if (in == null) { run.run(); return; }
    afterUnlock = run;
    startActivityForResult(in, UNLOCK);
  }

  // ───────── الشريط السريع ─────────
  String dockPkg(int i) {
    String saved = prefs.getString("dock" + i, null);
    if (saved != null) return saved;
    Intent in;
    if (i == 0) in = new Intent(Intent.ACTION_DIAL);
    else if (i == 1) in = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
    else if (i == 3) in = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    else in = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"));
    PackageManager pm = getPackageManager();
    ResolveInfo r = pm.resolveActivity(in, PackageManager.MATCH_DEFAULT_ONLY);
    if (r != null && pm.getLaunchIntentForPackage(pkg(r)) != null) return pkg(r);
    for (ResolveInfo c : pm.queryIntentActivities(in, 0))
      if (pm.getLaunchIntentForPackage(pkg(c)) != null) return pkg(c);
    return "";
  }

  void openDock(int i) {
    if (i == 2) { drawer(""); return; }
    String p = dockPkg(i);
    Intent in = getPackageManager().getLaunchIntentForPackage(p);
    if (in == null) pickDock(i); else guard(p, () -> open(in));
  }

  void pickDock(int slot) {
    if (slot == 2) { drawer(""); return; }
    List<ResolveInfo> all = allApps();
    String[] names = new String[all.size()];
    for (int i = 0; i < names.length; i++) names[i] = name(all.get(i));
    choose("اختر تطبيق الخانة", names, i -> {
      prefs.edit().putString("dock" + slot, pkg(all.get(i))).apply();
      home.invalidate();
    });
  }

  // ───────── البحث وكل التطبيقات ─────────
  // توحيد الحروف العربية وحذف التشكيل حتى يطابق البحث كل طرق الكتابة
  static String norm(String s) {
    return s.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065F\\u0670\\u0640\\u200E\\u200F]", "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        .replace('ؤ', 'و').replace('ئ', 'ي').replaceAll("\\s+", "");
  }

  void drawer(String query) {
    List<ResolveInfo> all = new ArrayList<>(apps), shown = new ArrayList<>();
    Dialog dialog = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setBackgroundColor(HomeView.DARK);
    box.setPadding(32, 32, 32, 0);
    EditText edit = new EditText(this);
    edit.setHint("البحث في التطبيقات...");
    edit.setSingleLine(true);
    edit.setTextColor(HomeView.IVORY);
    edit.setHintTextColor(0xFF9C8766);
    edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    TextView none = new TextView(this);
    none.setText("لا توجد نتائج");
    none.setTextColor(HomeView.GOLD);
    none.setGravity(android.view.Gravity.CENTER);
    ListView list = new ListView(this);
    int size = (int) (44 * getResources().getDisplayMetrics().density);
    BaseAdapter adapter = new BaseAdapter() {
      public int getCount() { return shown.size(); }
      public Object getItem(int i) { return shown.get(i); }
      public long getItemId(int i) { return i; }
      public android.view.View getView(int i, android.view.View old, android.view.ViewGroup parent) {
        TextView t = old != null ? (TextView) old : new TextView(MainActivity.this);
        t.setText(name(shown.get(i)));
        t.setTextSize(18);
        t.setTextColor(HomeView.IVORY);
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setPadding(16, 20, 16, 20);
        Drawable d = icon(shown.get(i)).getConstantState() == null ? icon(shown.get(i))
            : icon(shown.get(i)).getConstantState().newDrawable().mutate();
        d.setBounds(0, 0, size, size);
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(28);
        return t;
      }
    };
    list.setAdapter(adapter);
    list.setEmptyView(none);
    box.addView(edit);
    box.addView(none, new LinearLayout.LayoutParams(-1, 0, 1));
    box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    Runnable filter = () -> {
      String q = norm(edit.getText().toString());
      shown.clear();
      List<ResolveInfo> other = new ArrayList<>();
      for (ResolveInfo r : all) {
        String n = norm(name(r));
        if (n.startsWith(q)) shown.add(r);
        else if (n.contains(q) || norm(r.loadLabel(getPackageManager()).toString()).contains(q)
            || pkg(r).toLowerCase(Locale.ROOT).contains(q)) other.add(r);
      }
      shown.addAll(other);
      adapter.notifyDataSetChanged();
    };
    edit.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter.run(); }
      @Override public void afterTextChanged(Editable e) {}
    });
    edit.setOnEditorActionListener((v, id, event) -> {
      if (!shown.isEmpty()) { dialog.dismiss(); launch(shown.get(0)); }
      return true;
    });
    list.setOnItemClickListener((parent, view, pos, id) -> { dialog.dismiss(); launch(shown.get(pos)); });
    list.setOnItemLongClickListener((parent, view, pos, id) -> { dialog.dismiss(); menu(shown.get(pos)); return true; });
    edit.setText(query);
    edit.setSelection(edit.length());
    filter.run();
    dialog.setContentView(box);
    dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    edit.requestFocus();
    dialog.show();
  }

  void voice() {
    Intent in = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar");
    try { startActivityForResult(in, VOICE); }
    catch (ActivityNotFoundException e) { toast("البحث الصوتي غير متوفر"); }
  }

  // ───────── القوائم ─────────
  void choose(String title, String[] items, java.util.function.IntConsumer pick) {
    new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, i) -> pick.accept(i)).show();
  }
  void set(String k, int v) { prefs.edit().putInt(k, v).apply(); load(); }

  void menu(ResolveInfo app) {
    String p = pkg(app);
    boolean locked = prefs.getBoolean("lock:" + p, false);
    choose(name(app), new String[]{"فتح", "تغيير شكل الرمز", "تغيير الاسم", "صورة للبطاقة من المعرض",
        "العودة للتصميم الأصلي", "إخفاء التطبيق", locked ? "إلغاء القفل" : "قفل التطبيق", "معلومات / حذف"}, i -> {
      if (i == 0) launch(app);
      else if (i == 1) choose("الشكل", new String[]{"بستوني ♠", "قلب ♥", "ديناري ♦", "سباتي ♣"}, v -> set("suit:" + p, v));
      else if (i == 2) {
        EditText e = new EditText(this);
        e.setText(name(app));
        new AlertDialog.Builder(this).setTitle("الاسم").setView(e).setPositiveButton("حفظ", (d, w) -> {
          prefs.edit().putString("name:" + p, e.getText().toString().trim()).apply(); load();
        }).show();
      } else if (i == 3) { prefs.edit().putString("pending", p).apply(); pickImage(PICK_CARD); }
      else if (i == 4) { prefs.edit().remove("img:" + p).remove("suit:" + p).remove("name:" + p).apply(); load(); }
      else if (i == 5) guard(p, () -> { prefs.edit().putBoolean("hide:" + p, true).apply(); load(); });
      else if (i == 6) {
        if (locked) confirm(() -> prefs.edit().remove("lock:" + p).apply());
        else { prefs.edit().putBoolean("lock:" + p, true).apply(); toast("سيُطلب قفل الهاتف عند فتحه"); }
      } else open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
    });
  }

  void pickImage(int code) {
    try {
      startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), code);
    } catch (ActivityNotFoundException e) { toast("لا يوجد تطبيق لاختيار الصور"); }
  }

  void tool(int i) {
    if (i == 0) drawer("");
    else if (i == 1) themes();
    else if (i == 2) iconPacks();
    else if (i == 3) gestures();
    else if (i == 4) privacy();
    else if (i == 5) backup();
    else settings();
  }

  void themes() {
    choose("الثيمات والخلفيات", new String[]{"عاجي ذهبي", "ليلي ذهبي", "زمردي ذهبي", "خلفية من المعرض", "إزالة الخلفية"}, i -> {
      if (i < 3) prefs.edit().putInt("theme", i).remove("wall").apply();
      else if (i == 3) { pickImage(PICK_WALL); return; }
      else prefs.edit().remove("wall").apply();
      load();
    });
  }

  void iconPacks() {
    PackageManager pm = getPackageManager();
    List<ResolveInfo> packs = pm.queryIntentActivities(new Intent("org.adw.launcher.THEMES"), 0);
    String[] names = new String[packs.size() + 1];
    names[0] = "الأيقونات الأصلية";
    for (int i = 0; i < packs.size(); i++) names[i + 1] = packs.get(i).loadLabel(pm).toString();
    choose("حزم الأيقونات", names, i -> {
      prefs.edit().putString("pack", i == 0 ? "" : pkg(packs.get(i - 1))).apply();
      load();
    });
  }

  void loadIconPack() {
    packMap.clear();
    packRes = null;
    String pack = prefs.getString("pack", "");
    if (pack.isEmpty()) return;
    try {
      packRes = getPackageManager().getResourcesForApplication(pack);
      int id = packRes.getIdentifier("appfilter", "xml", pack);
      XmlPullParser x;
      if (id != 0) x = packRes.getXml(id);
      else {
        x = android.util.Xml.newPullParser();
        x.setInput(packRes.getAssets().open("appfilter.xml"), "UTF-8");
      }
      for (int e = x.next(); e != XmlPullParser.END_DOCUMENT; e = x.next())
        if (e == XmlPullParser.START_TAG && "item".equals(x.getName()))
          packMap.put(x.getAttributeValue(null, "component"), x.getAttributeValue(null, "drawable"));
    } catch (Exception e) { packRes = null; }
  }

  static final String[] ACTIONS = {"لا شيء", "البحث في التطبيقات", "الإعدادات", "لوحة الإشعارات"};
  void gestures() {
    choose("الإيماءات", new String[]{"السحب للأسفل", "النقر مرتين على الخلفية"}, g ->
        choose("الإجراء", ACTIONS, a -> prefs.edit().putInt("gesture" + g, a).apply()));
  }
  void gesture(int g) {
    int a = prefs.getInt("gesture" + g, g == 0 ? 1 : 0);
    if (a == 1) drawer("");
    else if (a == 2) settings();
    else if (a == 3) try {
      Object bar = getSystemService("statusbar");
      Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar);
    } catch (Exception e) { toast("غير مدعوم على هذا الجهاز"); }
  }

  void privacy() {
    choose("قفل التطبيقات وإخفاؤها", new String[]{"قفل أو إخفاء تطبيق", "إظهار التطبيقات المخفية"}, i -> {
      if (i == 0) {
        String[] names = new String[apps.size()];
        for (int k = 0; k < names.length; k++) names[k] = name(apps.get(k));
        choose("اختر التطبيق", names, k -> menu(apps.get(k)));
      } else confirm(() -> {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (k.startsWith("hide:")) ed.remove(k);
        ed.apply();
        load();
      });
    });
  }

  void backup() {
    choose("النسخ والاستعادة", new String[]{"حفظ نسخة احتياطية", "استعادة من ملف"}, i -> {
      Intent in = new Intent(i == 0 ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
          .addCategory(Intent.CATEGORY_OPENABLE).setType(i == 0 ? "application/json" : "*/*");
      if (i == 0) in.putExtra(Intent.EXTRA_TITLE, "royal-cards-backup.json");
      // الاستعادة قد تزيل الأقفال، لذا تتطلب قفل الهاتف
      Runnable go = () -> {
        try { startActivityForResult(in, i == 0 ? BACKUP : RESTORE); }
        catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات"); }
      };
      if (i == 0) go.run(); else confirm(go);
    });
  }

  void settings() {
    boolean sound = prefs.getBoolean("sound", true);
    choose("الإعدادات", new String[]{sound ? "إيقاف صوت المؤثرات" : "تشغيل صوت المؤثرات", "مدينة الطقس",
        "تعيين كلانشر افتراضي", "حول المطور"}, i -> {
      if (i == 0) prefs.edit().putBoolean("sound", !sound).apply();
      else if (i == 1) pickCity();
      else if (i == 2) open(new Intent(Settings.ACTION_HOME_SETTINGS));
      else new AlertDialog.Builder(this).setTitle("Royal Cards")
          .setMessage("تصميم وتطوير: " + DEVELOPER + "\nالإصدار 6.0\nبيانات الطقس: Open-Meteo.com")
          .setPositiveButton("حسناً", null).show();
    });
  }

  // ───────── الطقس ─────────
  void pickCity() {
    EditText e = new EditText(this);
    e.setText(prefs.getString("city", "عمّان"));
    new AlertDialog.Builder(this).setTitle("اسم المدينة").setView(e).setPositiveButton("حفظ", (d, w) -> {
      String city = e.getText().toString().trim();
      if (city.isEmpty()) return;
      new Thread(() -> {
        try {
          JSONObject o = json("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ar&name="
              + URLEncoder.encode(city, "UTF-8")).getJSONArray("results").getJSONObject(0);
          prefs.edit().putString("city", city).putString("lat", o.getString("latitude"))
              .putString("lon", o.getString("longitude")).apply();
          runOnUiThread(() -> fetchWeather(true));
        } catch (Exception ex) { runOnUiThread(() -> toast("لم أجد المدينة")); }
      }).start();
    }).show();
  }

  void fetchWeather(boolean force) {
    if (fetching || !force && System.currentTimeMillis() - prefs.getLong("weatherAt", 0) < 30 * 60000) return;
    fetching = true;
    String url = "https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&latitude="
        + prefs.getString("lat", "31.95") + "&longitude=" + prefs.getString("lon", "35.93");
    new Thread(() -> {
      try {
        JSONObject o = json(url).getJSONObject("current");
        prefs.edit().putInt("temp", (int) Math.round(o.getDouble("temperature_2m")))
            .putInt("code", o.getInt("weather_code")).putLong("weatherAt", System.currentTimeMillis()).apply();
      } catch (Exception ignored) {}
      runOnUiThread(() -> { fetching = false; home.invalidate(); });
    }).start();
  }

  JSONObject json(String url) throws IOException, JSONException {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setConnectTimeout(8000);
    c.setReadTimeout(8000);
    try (InputStream in = c.getInputStream()) { return new JSONObject(read(in)); }
    finally { c.disconnect(); }
  }
  String read(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[4096];
    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    return out.toString("UTF-8");
  }

  // ───────── النتائج ─────────
  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req == UNLOCK) {
      Runnable r = afterUnlock;
      afterUnlock = null;
      if (res == RESULT_OK && r != null) r.run();
      return;
    }
    if (res != RESULT_OK || data == null) return;
    if (req == VOICE) {
      ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (said != null && !said.isEmpty()) drawer(said.get(0));
      return;
    }
    Uri u = data.getData();
    if (u == null) return;
    if (req == PICK_CARD || req == PICK_WALL) {
      try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
      catch (SecurityException ignored) {}
      String k = req == PICK_WALL ? "wall" : "img:" + prefs.getString("pending", "");
      prefs.edit().putString(k, u.toString()).apply();
    } else if (req == BACKUP) {
      try (OutputStream out = getContentResolver().openOutputStream(u)) {
        out.write(new JSONObject(prefs.getAll()).toString().getBytes("UTF-8"));
        toast("تم الحفظ");
      } catch (Exception e) { toast("فشل الحفظ"); }
    } else if (req == RESTORE) {
      try (InputStream in = getContentResolver().openInputStream(u)) {
        JSONObject o = new JSONObject(read(in));
        SharedPreferences.Editor ed = prefs.edit().clear();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
          String k = it.next();
          Object v = o.get(k);
          if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
          else if (k.equals("weatherAt")) ed.putLong(k, ((Number) v).longValue());
          else if (v instanceof Number) ed.putInt(k, ((Number) v).intValue());
          else ed.putString(k, v.toString());
        }
        ed.apply();
        toast("تمت الاستعادة");
        load();
      } catch (Exception e) { toast("ملف غير صالح"); }
    }
  }
}
