package com.reomusic.rust;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class MainActivity extends Activity {
  static final int BG = 0xff140f0d,
      CARD = 0xff281b18,
      INK = 0xffffede6,
      SOFT = 0xffd8beb5,
      VIOLET = 0xffffb79b,
      MINT = 0xffffd3bc,
      DARK = 0xff40190c;
  static final int FILL = -1, WRAP = -2;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final ExecutorService io = Executors.newSingleThreadExecutor();
  private final Map<String, TextView> tabs = new LinkedHashMap<>();
  private final Songs rows = new Songs();
  private Player player;
  private JSONObject state, track;
  private FrameLayout root;
  private LinearLayout lyrics;
  private TextView earlier, activeLine, upcoming, lyricsButton;
  private String lyricUri;
  private int lastLine = -1;
  private boolean showLyrics;

  private LinearLayout mini, full, empty, emptyButtons, library;
  private ListView songs;
  private TextView header,
      count,
      miniTitle,
      miniArtist,
      title,
      artist,
      elapsed,
      total,
      rate,
      timer,
      repeatOne,
      emptyTitle,
      emptyText,
      queue,
      order;
  private EditText search;
  private ImageButton miniPlay, play, like, shuffle, repeat, clear, listMenu;
  private ProgressBar progress;
  private SeekBar seek;
  private Cover art, small, record;
  private String coverUri = "";
  private List<Uri> pending;
  private boolean pendingScan;
  private boolean dragging, busy, started, expanded, clearing;
  private int rowCount;
  private final ServiceConnection connection =
      new ServiceConnection() {
        public void onServiceConnected(ComponentName component, IBinder binder) {
          player = ((Player.Link) binder).get();
          player.observer = MainActivity.this::render;
          if (pendingScan) {
            pendingScan = false;
            player.importFiles(pending);
            pending = null;
          }
          if (player.state != null) render(player.state);
        }

        public void onServiceDisconnected(ComponentName c) {
          player = null;
        }
      };

  private int dp(int n) {
    return n < 1 ? n : Math.round(n * getResources().getDisplayMetrics().density);
  }

  private String str(int id) {
    return getString(id);
  }

  private void send(String op, String arg) {
    if (player != null) player.send(op, arg);
  }

  private void event(String op) {
    send(op, "");
  }

  private GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  private <T extends View> T add(LinearLayout box, T view, int w, int h, float weight) {
    box.addView(view, new LinearLayout.LayoutParams(dp(w), dp(h), weight));
    return view;
  }

  private LinearLayout box(boolean column) {
    LinearLayout b = new LinearLayout(this);
    b.setOrientation(column ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    b.setGravity(column ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
    return b;
  }

  private TextView label(String s, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  private TextView button(String title, boolean primary, Runnable action) {
    TextView t = label(title, 14, primary ? DARK : INK, true);
    t.setPadding(dp(15), 0, dp(15), 0);
    t.setGravity(Gravity.CENTER);
    t.setBackground(shape(primary ? VIOLET : CARD, 24));
    t.setOnClickListener(v -> action.run());
    t.setFocusable(true);
    return t;
  }

  private ImageButton icon(int drawable, int name, Runnable action) {
    ImageButton b = new ImageButton(this);
    b.setImageResource(drawable);
    b.setContentDescription(str(name));
    b.setColorFilter(INK);
    b.setPadding(dp(10), dp(10), dp(10), dp(10));
    b.setScaleType(ImageView.ScaleType.FIT_CENTER);
    b.setBackgroundResource(android.R.drawable.list_selector_background);
    b.setOnClickListener(v -> action.run());
    return b;
  }

  private void space(LinearLayout parent, int size) {
    boolean vert = parent.getOrientation() == LinearLayout.VERTICAL;
    add(parent, new Space(this), vert ? 1 : size, vert ? size : 1, 0);
  }

  private String artist(JSONObject song) {
    String a = song.optString("artist");
    return a.isEmpty() ? str(R.string.artist) : a;
  }

  private static String time(int ms) {
    int s = Math.max(0, ms / 1000);
    return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
  }

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    root = new FrameLayout(this);
    root.setBackgroundColor(BG);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      root.setOnApplyWindowInsetsListener(
          (v, i) -> {
            Insets in =
                i.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
            v.setPadding(in.left, in.top, in.right, in.bottom);
            return i;
          });
    }
    library = box(true);
    root.addView(library, new FrameLayout.LayoutParams(FILL, FILL));
    library.setPadding(dp(18), dp(10), dp(18), dp(10));
    LinearLayout bar = add(library, box(false), FILL, 52, 0);
    ImageView logo = add(bar, new ImageView(this), 40, 40, 0);
    logo.setBackground(shape(0xff050824, 13));
    logo.setClipToOutline(true);
    logo.setImageResource(R.drawable.reo_launcher_mark);
    space(bar, 10);
    add(bar, label(str(R.string.app_name), 21, INK, true), 0, WRAP, 1);
    ImageButton plus = add(bar, icon(R.drawable.add, R.string.add, this::chooseSource), 44, 44, 0);
    plus.setBackground(shape(CARD, 22));
    plus.setColorFilter(VIOLET);
    space(library, 16);
    LinearLayout find = add(library, box(false), FILL, 50, 0);
    find.setBackground(shape(CARD, 20));
    find.setPadding(dp(13), 0, dp(4), 0);
    ImageView mag = add(find, new ImageView(this), 21, 21, 0);
    mag.setImageResource(R.drawable.search);
    mag.setColorFilter(SOFT);
    search = add(find, new EditText(this), 0, FILL, 1);
    search.setBackground(null);
    search.setHint(R.string.search);
    search.setHintTextColor(SOFT);
    search.setTextColor(INK);
    search.setTextSize(15);
    search.setPadding(dp(10), 0, 0, 0);
    search.setSingleLine(true);
    search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    search.setOnEditorActionListener(
        (t, a, k) -> {
          keyboardOff();
          return true;
        });
    clear = add(find, icon(R.drawable.close, R.string.clear, () -> search.setText("")), 42, 42, 0);
    clear.setVisibility(View.GONE);
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable s) {
            clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            if (!clearing) {
              send("search", s.toString());
              songs.setSelection(0);
            }
          }
        });
    space(library, 15);
    HorizontalScrollView scroll = add(library, new HorizontalScrollView(this), FILL, 40, 0);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout filters = box(false);
    scroll.addView(filters);
    tab(filters, "songs", R.string.library);
    tab(filters, "favorites", R.string.favorites);
    tab(filters, "queue", R.string.queue);
    tab(filters, "list", R.string.playlists);
    LinearLayout heading = add(library, box(false), FILL, 66, 0);
    header = add(heading, label("", 21, INK, true), 0, WRAP, 1);
    count = add(heading, label("", 12, SOFT, false), WRAP, WRAP, 0);
    space(heading, 6);
    order =
        add(
            heading,
            button(
                "",
                false,
                () -> {
                  event("sort");
                  songs.setSelection(0);
                }),
            WRAP,
            36,
            0);
    order.setContentDescription(str(R.string.sort));
    listMenu =
        add(heading, icon(R.drawable.more, R.string.delete_list, this::deleteList), 40, 44, 0);
    FrameLayout body = add(library, new FrameLayout(this), FILL, 0, 1);
    songs = new ListView(this);
    songs.setDivider(null);
    songs.setAdapter(rows);
    songs.setOnItemClickListener(
        (p, v, i, id) -> {
          keyboardOff();
          send("play", v.getTag().toString());
        });
    songs.setOnItemLongClickListener(
        (p, v, i, id) -> {
          options(Core.event("row", "" + i));
          return true;
        });
    body.addView(songs, new FrameLayout.LayoutParams(FILL, FILL));
    ScrollView blank = new ScrollView(this);
    blank.setFillViewport(true);
    blank.setVerticalScrollBarEnabled(false);
    empty = box(true);
    empty.setGravity(Gravity.CENTER);
    blank.addView(empty);
    body.addView(blank, new FrameLayout.LayoutParams(FILL, FILL));
    songs.setEmptyView(blank);
    int artwork = Math.min(162, Math.max(94, getResources().getConfiguration().screenHeightDp / 5));
    record = add(empty, new Cover(this), artwork, artwork, 0);
    record.setRotation(-9);
    space(empty, 25);
    emptyTitle = add(empty, label(str(R.string.loading), 22, INK, true), WRAP, WRAP, 0);
    emptyText = add(empty, label("", 15, SOFT, false), FILL, WRAP, 0);
    emptyText.setSingleLine(false);
    emptyText.setGravity(Gravity.CENTER);
    emptyText.setPadding(dp(12), dp(8), dp(12), dp(18));
    emptyText.setLineSpacing(0, 1.13f);
    emptyButtons = add(empty, box(false), WRAP, 48, 0);
    add(emptyButtons, button(str(R.string.scan), true, this::scan), WRAP, 48, 0);
    space(emptyButtons, 8);
    add(emptyButtons, button(str(R.string.pick), false, this::pick), WRAP, 48, 0);
    space(empty, 12);
    mini = add(library, box(true), FILL, 76, 0);
    mini.setVisibility(View.GONE);
    mini.setPadding(dp(10), dp(3), dp(6), dp(4));
    mini.setBackground(shape(0xff714538, 22));
    mini.setOnClickListener(v -> expand(true));
    LinearLayout strip = add(mini, box(false), FILL, 0, 1);
    small = add(strip, new Cover(this), 49, 49, 0);
    space(strip, 11);
    LinearLayout info = add(strip, box(true), 0, WRAP, 1);
    miniTitle = add(info, label("", 15, INK, true), FILL, WRAP, 0);
    miniArtist = add(info, label("", 13, SOFT, false), FILL, WRAP, 0);
    miniPlay = add(strip, icon(R.drawable.play, R.string.play, () -> event("toggle")), 46, 46, 0);
    add(strip, icon(R.drawable.next, R.string.next, () -> event("next")), 46, 46, 0);
    progress =
        add(
            mini,
            new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal),
            FILL,
            4,
            0);
    progress.setPadding(dp(11), 0, dp(11), 0);
    playerLayout();
    setContentView(root);
    if (saved != null) {
      expanded = saved.getBoolean("expanded");
      lyricUri = saved.getString("lyricUri");
    }
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(
              android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
    bindService(new Intent(this, Player.class), connection, BIND_AUTO_CREATE);
  }

  private void playerLayout() {
    full = box(true);
    root.addView(full, new FrameLayout.LayoutParams(FILL, FILL));
    full.setVisibility(View.GONE);
    full.setPadding(dp(21), dp(8), dp(21), dp(14));
    full.setBackground(
        new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xff252343, BG, BG}));
    LinearLayout top = add(full, box(false), FILL, 52, 0);
    add(top, icon(R.drawable.down, R.string.collapse, () -> expand(false)), 48, 48, 0);
    TextView now = add(top, label(str(R.string.now), 12, VIOLET, true), 0, WRAP, 1);
    now.setGravity(Gravity.CENTER);
    now.setLetterSpacing(0.16f);
    add(top, icon(R.drawable.more, R.string.options, () -> options(track)), 48, 48, 0);
    FrameLayout canvas = add(full, new FrameLayout(this), FILL, 0, 1);
    art = new Cover(this);
    canvas.addView(art, new FrameLayout.LayoutParams(FILL, FILL));
    lyrics = box(true);
    lyrics.setGravity(Gravity.CENTER);
    lyrics.setPadding(dp(18), 0, dp(18), 0);
    lyrics.setBackground(shape(0xff1e1d35, 26));
    canvas.addView(lyrics, new FrameLayout.LayoutParams(FILL, FILL));
    earlier = add(lyrics, label("", 16, SOFT, false), FILL, WRAP, 0);
    activeLine = add(lyrics, label("", 23, MINT, true), FILL, WRAP, 0);
    upcoming = add(lyrics, label("", 16, SOFT, false), FILL, WRAP, 0);
    for (TextView line : new TextView[] {earlier, activeLine, upcoming}) {
      line.setSingleLine(false);
      line.setMaxLines(line == activeLine ? 4 : 2);
      line.setGravity(Gravity.CENTER);
      line.setPadding(0, dp(9), 0, dp(9));
    }
    lyrics.setVisibility(View.GONE);
    space(full, 10);
    lyricsButton = add(full, button(str(R.string.lyrics), false, this::switchLyrics), WRAP, 38, 0);
    lyricsButton.setOnLongClickListener(
        v -> {
          attachLyrics();
          return true;
        });
    space(full, 8);
    LinearLayout names = add(full, box(false), FILL, 66, 0);
    LinearLayout details = add(names, box(true), 0, WRAP, 1);
    title = add(details, label("", 24, INK, true), FILL, WRAP, 0);
    artist = add(details, label("", 16, SOFT, false), FILL, WRAP, 0);
    like =
        add(
            names,
            icon(R.drawable.outline, R.string.favorite, () -> send("like", track.optString("id"))),
            48,
            48,
            0);
    seek = add(full, new SeekBar(this), FILL, 42, 0);
    seek.setContentDescription(str(R.string.seek));
    seek.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {
            dragging = true;
          }

          public void onProgressChanged(SeekBar b, int ms, boolean user) {
            if (user) elapsed.setText(time(ms));
          }

          public void onStopTrackingTouch(SeekBar b) {
            if (player != null) player.seek(b.getProgress());
            dragging = false;
          }
        });
    LinearLayout times = add(full, box(false), FILL, 22, 0);
    elapsed = add(times, label("0:00", 13, SOFT, false), 0, FILL, 1);
    total = add(times, label("0:00", 13, SOFT, false), WRAP, FILL, 0);
    LinearLayout transport = add(full, box(false), FILL, 96, 0);
    transport.setGravity(Gravity.CENTER);
    shuffle =
        add(
            transport,
            icon(R.drawable.shuffle, R.string.shuffle, () -> event("shuffle")),
            44,
            44,
            0);
    add(transport, icon(R.drawable.prev, R.string.previous, () -> event("prev")), 0, 58, 1);
    play = add(transport, icon(R.drawable.play, R.string.play, () -> event("toggle")), 72, 72, 0);
    play.setBackground(shape(VIOLET, 36));
    play.setPadding(dp(16), dp(16), dp(16), dp(16));
    play.setColorFilter(DARK);
    add(transport, icon(R.drawable.next, R.string.next, () -> event("next")), 0, 58, 1);
    FrameLayout cycle = add(transport, new FrameLayout(this), 44, 48, 0);
    repeat = icon(R.drawable.repeat, R.string.repeat, () -> event("repeat"));
    cycle.addView(repeat, new FrameLayout.LayoutParams(FILL, FILL));
    repeatOne = label("1", 10, VIOLET, true);
    repeatOne.setGravity(Gravity.CENTER);
    cycle.addView(repeatOne, new FrameLayout.LayoutParams(FILL, FILL));
    LinearLayout tools = add(full, box(false), FILL, 48, 0);
    rate = add(tools, button("", false, () -> event("speed")), 0, FILL, 1);
    rate.setContentDescription(str(R.string.speed));
    space(tools, 7);
    timer = add(tools, button("", false, this::sleep), 0, FILL, 1.4f);
    timer.setContentDescription(str(R.string.sleep));
    space(tools, 7);
    queue =
        add(
            tools,
            button(
                "",
                false,
                () -> {
                  expand(false);
                  select("queue");
                }),
            0,
            FILL,
            1.3f);
  }

  private void tab(LinearLayout parent, String code, int label) {
    TextView chip =
        add(
            parent,
            button(
                str(label),
                false,
                () -> {
                  if (code.equals("list")) lists(-1);
                  else select(code);
                }),
            WRAP,
            FILL,
            0);
    tabs.put(code, chip);
    space(parent, 7);
  }

  private void keyboardOff() {
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(), 0);
    search.clearFocus();
  }

  private void clearQuery() {
    clearing = true;
    search.setText("");
    clearing = false;
    keyboardOff();
  }

  private void select(String tab) {
    clearQuery();
    send("tab", tab);
    songs.setSelection(0);
  }

  private void expand(boolean yes) {
    if (yes && track == null) return;
    keyboardOff();
    expanded = yes;
    full.setVisibility(yes ? View.VISIBLE : View.GONE);
    library.setVisibility(yes ? View.GONE : View.VISIBLE);
    tick();
  }

  private void goBack() {
    if (expanded) expand(false);
    else if (search.length() > 0) search.setText("");
    else if (state != null && !"songs".equals(state.optString("tab"))) select("songs");
    else finish();
  }

  @Override
  public void onBackPressed() {
    goBack();
  }

  @Override
  protected void onStart() {
    super.onStart();
    started = true;
    tick();
  }

  @Override
  protected void onStop() {
    started = false;
    handler.removeCallbacks(refresh);
    super.onStop();
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    b.putBoolean("expanded", expanded);
    b.putString("lyricUri", lyricUri);
    super.onSaveInstanceState(b);
  }

  @Override
  protected void onDestroy() {
    if (player != null) player.observer = null;
    unbindService(connection);
    io.shutdownNow();
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }

  private final Runnable refresh = this::tick;

  private void tick() {
    handler.removeCallbacks(refresh);
    if (!started || track == null || player == null) return;
    int dur = player.duration();
    if (dur == 0) dur = track.optInt("ms");
    int pos = player.position();
    progress.setMax(Math.max(1, dur));
    progress.setProgress(pos);
    if (!dragging) {
      seek.setMax(Math.max(1, dur));
      seek.setProgress(pos);
      elapsed.setText(time(pos));
      total.setText(time(dur));
    }
    if (expanded && showLyrics && !dragging) {
      JSONObject lines = Core.event("lyric", String.valueOf(pos));
      int line = lines.optInt("line");
      if (line != lastLine) {
        lastLine = line;
        earlier.setText(lines.optString("previous"));
        activeLine.setText(lines.optString("current"));
        upcoming.setText(lines.optString("next"));
      }
    }
    long remaining = state.optLong("sleep") - System.currentTimeMillis() / 1000;
    timer.setText(
        remaining > 0 ? getString(R.string.minutes, (remaining + 59) / 60) : str(R.string.sleep));
    if (state.optBoolean("playing") || remaining > 0)
      handler.postDelayed(refresh, expanded ? (showLyrics ? 200 : 400) : 900);
  }

  private void render(JSONObject data) {
    if (isDestroyed()) return;
    if (data.has("error")) {
      emptyTitle.setText(data.optString("error"));
      emptyButtons.setVisibility(View.GONE);
      return;
    }
    busy = player != null && player.scanning;
    if (!data.optString("query").equals(search.getText().toString().toLowerCase(Locale.ROOT))) {
      clearing = true;
      search.setText(data.optString("query"));
      search.setSelection(search.length());
      clearing = false;
    }
    state = data;
    track = data.optJSONObject("track");
    rowCount = data.optInt("count");
    String tab = data.optString("tab");
    for (Map.Entry<String, TextView> e : tabs.entrySet()) {
      boolean selected = tab.equals(e.getKey());
      TextView v = e.getValue();
      v.setSelected(selected);
      v.setTextColor(selected ? DARK : SOFT);
      v.setBackground(shape(selected ? VIOLET : CARD, 22));
    }
    header.setText(data.optString("title"));
    count.setText(rowCount == 1 ? str(R.string.track) : getString(R.string.tracks, rowCount));
    order.setText(data.optString("sort"));
    order.setVisibility(tab.equals("songs") || tab.equals("favorites") ? View.VISIBLE : View.GONE);
    listMenu.setVisibility(tab.equals("list") ? View.VISIBLE : View.GONE);
    boolean fresh = data.optInt("total") == 0 && tab.equals("songs");
    boolean filtering = search.length() > 0;
    emptyTitle.setText(
        busy
            ? R.string.working
            : filtering ? R.string.no_results : fresh ? R.string.intro : R.string.empty);
    emptyText.setText(
        filtering
            ? ""
            : str(
                fresh
                    ? R.string.permission
                    : tab.equals("queue")
                        ? R.string.empty_queue
                        : tab.equals("favorites") ? R.string.empty_fav : R.string.empty_list));
    emptyButtons.setVisibility(fresh && !filtering && !busy ? View.VISIBLE : View.GONE);
    rows.notifyDataSetChanged();
    if (track == null) {
      coverUri = "";
      mini.setVisibility(View.GONE);
      if (expanded) expand(false);
      return;
    }
    mini.setVisibility(View.VISIBLE);
    if (expanded && full.getVisibility() != View.VISIBLE) expand(true);
    String t = track.optString("title"), a = artist(track);
    title.setText(t);
    miniTitle.setText(t);
    artist.setText(a);
    miniArtist.setText(a);
    String uri = track.optString("uri");
    if (!uri.equals(coverUri)) {
      coverUri = uri;
      int id = uri.hashCode();
      lastLine = -1;
      showLyrics = false;
      art.update(id, null);
      small.update(id, null);
      io.execute(
          () -> {
            Bitmap bmp = Library.art(getApplicationContext(), uri);
            if (bmp != null)
              runOnUiThread(
                  () -> {
                    if (uri.equals(coverUri) && !isDestroyed()) {
                      art.update(id, bmp);
                      small.update(id, bmp);
                    }
                  });
          });
    }
    boolean hasLyrics = track.optBoolean("lyrics");
    if (!hasLyrics) showLyrics = false;
    lyricsButton.setText(
        showLyrics ? R.string.cover : hasLyrics ? R.string.lyrics : R.string.attach);
    lyrics.setVisibility(showLyrics ? View.VISIBLE : View.GONE);
    art.setVisibility(showLyrics ? View.INVISIBLE : View.VISIBLE);
    boolean playing = data.optBoolean("playing"), liked = track.optBoolean("liked");
    for (ImageButton b : new ImageButton[] {miniPlay, play}) {
      b.setImageResource(playing ? R.drawable.pause : R.drawable.play);
      b.setContentDescription(str(playing ? R.string.pause : R.string.play));
    }
    like.setImageResource(liked ? R.drawable.heart : R.drawable.outline);
    like.setColorFilter(liked ? MINT : INK);
    like.setContentDescription(str(liked ? R.string.unfavorite : R.string.favorite));
    shuffle.setColorFilter(data.optBoolean("shuffle") ? MINT : SOFT);
    shuffle.setContentDescription(
        str(data.optBoolean("shuffle") ? R.string.shuffle_on : R.string.shuffle));
    int mode = data.optInt("repeat");
    repeat.setColorFilter(mode == 0 ? SOFT : VIOLET);
    repeat.setContentDescription(
        str(mode == 0 ? R.string.repeat : mode == 1 ? R.string.repeat_all : R.string.repeat_one));
    repeatOne.setVisibility(mode == 2 ? View.VISIBLE : View.GONE);
    rate.setText(data.optString("rate") + "×");
    queue.setText(getString(R.string.playing_queue, data.optInt("queue")));
    tick();
  }

  private final class Songs extends BaseAdapter {
    public int getCount() {
      return rowCount;
    }

    public JSONObject getItem(int i) {
      return Core.event("row", Integer.toString(i));
    }

    public long getItemId(int i) {
      return i;
    }

    public View getView(int pos, View recycled, ViewGroup parent) {
      Item view = recycled instanceof Item ? (Item) recycled : new Item();
      view.bind(getItem(pos));
      return view;
    }
  }

  private final class Item extends LinearLayout {
    private final Cover cover;
    private final TextView name, sub, length;
    private final ImageButton more;

    Item() {
      super(MainActivity.this);
      setOrientation(HORIZONTAL);
      setGravity(Gravity.CENTER_VERTICAL);
      setPadding(0, dp(8), 0, dp(8));
      cover = add(this, new Cover(MainActivity.this), 52, 52, 0);
      space(this, 13);
      LinearLayout text = add(this, box(true), 0, WRAP, 1);
      name = add(text, label("", 16, INK, true), FILL, WRAP, 0);
      sub = add(text, label("", 13, SOFT, false), FILL, WRAP, 0);
      space(this, 6);
      length = add(this, label("", 12, SOFT, false), WRAP, WRAP, 0);
      more = add(this, icon(R.drawable.more, R.string.options, () -> {}), 42, 48, 0);
      more.setFocusable(false);
    }

    void bind(JSONObject song) {
      setTag(song.optInt("id"));
      cover.update(song.optString("uri").hashCode(), null);
      name.setText(song.optString("title"));
      sub.setText(artist(song));
      boolean current = track != null && track.optInt("id") == song.optInt("id");
      name.setTextColor(current ? MINT : INK);
      length.setText((song.optBoolean("liked") ? "♥  " : "") + time(song.optInt("ms")));
      length.setTextColor(song.optBoolean("liked") ? VIOLET : SOFT);
      more.setOnClickListener(v -> options(song));
    }
  }

  private void switchLyrics() {
    if (track == null) return;
    if (!track.optBoolean("lyrics")) {
      attachLyrics();
      return;
    }
    showLyrics = !showLyrics;
    lastLine = -1;
    render(state);
  }

  private void attachLyrics() {
    if (track == null) return;
    lyricUri = track.optString("uri");
    startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*"),
        12);
  }

  private void readLyrics(Uri document, String forSong) {
    io.execute(
        () -> {
          try (java.io.InputStream in = getContentResolver().openInputStream(document);
              java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            if (in == null) throw new java.io.IOException();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
              if (out.size() + n > 524288) throw new java.io.IOException();
              out.write(buf, 0, n);
            }
            String text =
                java.nio.charset.StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(out.toByteArray()))
                    .toString();
            runOnUiThread(
                () -> {
                  if (isDestroyed()) return;
                  send("attach", forSong + "\n" + text);
                  if (track != null
                      && forSong.equals(track.optString("uri"))
                      && track.optBoolean("lyrics")) {
                    lastLine = -1;
                    showLyrics = true;
                    render(state);
                  }
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> Toast.makeText(this, R.string.lyrics_error, Toast.LENGTH_LONG).show());
          }
        });
  }

  private void pick() {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(i, 10);
  }

  private void scan() {
    String read =
        Build.VERSION.SDK_INT >= 33
            ? Manifest.permission.READ_MEDIA_AUDIO
            : Manifest.permission.READ_EXTERNAL_STORAGE;
    if (checkSelfPermission(read) == PackageManager.PERMISSION_GRANTED) importFiles(null);
    else requestPermissions(new String[] {read}, 11);
  }

  private void chooseSource() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.add)
        .setItems(
            new String[] {str(R.string.scan), str(R.string.pick)},
            (d, i) -> {
              if (i == 0) scan();
              else pick();
            })
        .show();
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    if (request == 11) {
      if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) importFiles(null);
      else Toast.makeText(this, R.string.denied, Toast.LENGTH_LONG).show();
    }
  }

  @Override
  protected void onActivityResult(int request, int result, Intent intent) {
    super.onActivityResult(request, result, intent);
    if (request == 12
        && result == RESULT_OK
        && intent != null
        && intent.getData() != null
        && lyricUri != null) {
      readLyrics(intent.getData(), lyricUri);
      return;
    }
    if (request != 10 || result != RESULT_OK || intent == null) return;
    List<Uri> uris = new ArrayList<>();
    ClipData clip = intent.getClipData();
    if (clip != null) {
      for (int i = 0; i < clip.getItemCount(); i++) {
        Uri uri = clip.getItemAt(i).getUri();
        if (uri != null) uris.add(uri);
      }
    } else if (intent.getData() != null) uris.add(intent.getData());
    if (!uris.isEmpty()) importFiles(uris);
  }

  private void importFiles(List<Uri> files) {
    if (busy) return;
    clearQuery();
    songs.setSelection(0);
    if (player == null) {
      pending = files;
      pendingScan = true;
    } else player.importFiles(files);
  }

  private void options(JSONObject song) {
    if (song == null) return;
    String id = song.optString("id");
    ArrayList<String> items = new ArrayList<>();
    items.add(str(song.optBoolean("liked") ? R.string.unfavorite : R.string.favorite));
    items.add(str(R.string.play_next));
    items.add(str(R.string.add_list));
    items.add(str(R.string.remove));
    if (state.optString("tab").equals("list")) items.add(str(R.string.unlist));
    new AlertDialog.Builder(this)
        .setTitle(song.optString("title"))
        .setItems(
            items.toArray(new String[0]),
            (d, i) -> {
              switch (i) {
                case 0:
                  send("like", id);
                  break;
                case 1:
                  send("enqueue", id);
                  break;
                case 2:
                  lists(song.optInt("id"));
                  break;
                case 3:
                  new AlertDialog.Builder(this)
                      .setTitle(R.string.remove)
                      .setMessage(R.string.keep)
                      .setNegativeButton(android.R.string.cancel, null)
                      .setPositiveButton(R.string.remove, (x, y) -> send("remove", id))
                      .show();
                  break;
                case 4:
                  send("unlist", id + "\n" + state.optString("list"));
                  break;
              }
            })
        .show();
  }

  private void lists(int id) {
    JSONArray names = Core.event("lists", "").optJSONArray("names");
    if (names == null) return;
    String[] choices = new String[names.length() + 1];
    choices[0] = str(R.string.new_list);
    for (int i = 0; i < names.length(); i++) choices[i + 1] = names.optString(i);
    new AlertDialog.Builder(this)
        .setTitle(id < 0 ? R.string.playlists : R.string.add_list)
        .setItems(
            choices,
            (d, i) -> {
              if (i > 0) {
                chooseList(choices[i], id);
                return;
              }
              EditText input = new EditText(this);
              input.setSingleLine();
              input.setHint(R.string.list_name);
              input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(60)});
              new AlertDialog.Builder(this)
                  .setTitle(R.string.new_list)
                  .setView(input)
                  .setNegativeButton(android.R.string.cancel, null)
                  .setPositiveButton(
                      R.string.create, (x, y) -> chooseList(input.getText().toString(), id))
                  .show();
            })
        .show();
  }

  private void chooseList(String name, int id) {
    if (id < 0) {
      clearQuery();
      songs.setSelection(0);
    }
    send("list", (id < 0 ? "" : id + "\n") + name.trim());
  }

  private void deleteList() {
    String name = state.optString("list");
    new AlertDialog.Builder(this)
        .setTitle(R.string.delete_list)
        .setMessage(R.string.delete_confirm)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(
            R.string.delete_list,
            (d, i) -> {
              clearQuery();
              send("deleteList", name);
            })
        .show();
  }

  private void sleep() {
    int[] times = {0, 15, 30, 45, 60, 90};
    String[] labels = new String[times.length];
    labels[0] = str(R.string.off);
    for (int i = 1; i < times.length; i++) labels[i] = getString(R.string.minutes, times[i]);
    new AlertDialog.Builder(this)
        .setTitle(R.string.sleep)
        .setItems(labels, (d, i) -> send("sleep", "" + times[i]))
        .show();
  }
}
