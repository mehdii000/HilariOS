package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.ClipboardManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.os.Process;
import android.provider.MediaStore;
import android.text.*;
import android.util.Log;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import android.window.OnBackInvokedDispatcher;
import android.window.SplashScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The home screen itself: touch, paging, folders, launching. */
public final class Home extends Activity {
  static final Handler main = new Handler(Looper.getMainLooper());
  static volatile boolean front, stopped;

  /** something is open that the back gesture can close */
  static volatile boolean modal;

  /** Android's own closing motion is over, so nothing but the home screen is behind our sheet. */
  static volatile boolean settled = true;
  static volatile Home self;
  /** How often something else has come to the front. */
  static volatile int left;
  /** Nothing of HyperOS lies over it. */
  static volatile boolean focused;
  private long resumedAt, startedAt;
  private Pad pad;
  private final BroadcastReceiver tick = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      String a = i.getAction();
      if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
        if (!Scene.battery(i)) return;
      } else {
        if (!Intent.ACTION_TIME_TICK.equals(a)) Scene.clockChanged();
        else {
          numbers();
          asks();
        }
        Live.tick();
      }
      pad.invalidate();
    }
  };

  private void numbers() {
    Library.work.execute(() -> {
      if (Scene.ready && Layout.fetch(Gestures.real(this))) Scene.changed(Gestures.real(this), null);
      if (Scene.ready && Scene.system(Gestures.real(this))) runOnUiThread(pad::invalidate);
    });
  }

  /** After a start everything needs a moment, and HyperOS writes its own permissions over ours. */
  private static final long CALM = 1500, FRESH = 8000;

  /**
   * When there is a quiet moment: is something missing that only the owner of the phone can allow? Without our
   * gestures the phone must work as it does without us.
   */
  private void asks() {
    main.removeCallbacks(ask0);
    main.postDelayed(ask0, Math.max(CALM, FRESH - (SystemClock.uptimeMillis() - Process.getStartUptimeMillis())));
  }

  private final Runnable ask0 = () -> Library.work.execute(() -> {
    // Only as the home screen: with another one in use these two belong to that one, and we would fight it every minute
    if (Gestures.self == null && getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME)) {
      Gestures.popups(this, true);
      Gestures.buttons(this, true);
    }
    Setup.Step s = Setup.missing(this);
    if (s != null) runOnUiThread(() -> ask(s));
  });

  private void ask(Setup.Step s) {
    if (self != this || pad == null || !front || !focused || !Scene.ready || modal || Rescue.on
        || getSystemService(KeyguardManager.class).isKeyguardLocked())
      return;
    synchronized (Scene.class) { Setup.ask(this, s); }
    modal();
    pad.run();
  }

  /** The real state of the torch, whoever switched it. */
  private final Runnable torch = () -> {
    boolean now = Lamp.on;
    runOnUiThread(() -> {
      Scene.torch(now);
      if (pad != null) pad.invalidate();
    });
  };

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    Rescue.guard(this);
    if (Rescue.bad(this)) {
      Rescue.show(this);
      return;
    } // from here on "pad" says whether there is a home screen at all
    Buzz.init(this);
    Library.context(this);
    self = this;
    Window w = getWindow();
    w.setDecorFitsSystemWindows(false);
    w.setNavigationBarContrastEnforced(false);
    WindowManager.LayoutParams lp = w.getAttributes();
    lp.preferredRefreshRate = 120;
    w.setAttributes(lp);
    FrameLayout root = new FrameLayout(this);
    FrameLayout sheet = new FrameLayout(this);
    root.addView(Size.fit(sheet), Scene.W, Scene.H);
    sheet.addView(pad = new Pad(this));
    field(root, sheet);
    setContentView(root);
    w.getInsetsController().setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
    // or plain Android takes every pull from the top away from us (Gestures.robbed)
    if (!Setup.xiaomi())
      w.getInsetsController().setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
    for (String a :
        new String[] {Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED})
      f.addAction(a);
    registerReceiver(tick, f);
    getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, pad::back);
    Lamp.listen(this, torch);
    if (!Scene.ready)
      new Thread(() -> {
        try {
          long t = SystemClock.uptimeMillis();
          Scene.load(Gestures.real(this));
          Log.i("HilariOS", "loaded in " + (SystemClock.uptimeMillis() - t) + " ms");
        } catch (Exception | Error e) {
          Log.e("HilariOS", "load", e);
          runOnUiThread(() -> Rescue.show(this));
          return;
        }
        runOnUiThread(pad::invalidate);
      }, "load").start();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (pad == null) return;
    front = true;
    asks();
    resumedAt = SystemClock.uptimeMillis();
    Gestures g = Gestures.self;
    if (g != null) {
      g.sync();
      g.ui.post(g.stage::homeCame);
      g.ui.post(() -> g.control.front(null));
      g.ui.post(g::cameBack);
      g.home();
    }
    pad.light.on();
    pad.removeCallbacks(pad.blur);
    pad.postDelayed(pad.blur, 900);
    pad.told = -1;
    pad.where();
    Style.phone(this, getResources().getConfiguration());
    Live.tick();
    pad.invalidate();
    numbers();
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (pad == null) return;
    pad.light.off();
    if (self != this) return;
    front = settled = false;
    left++;
    pad.stop();
    pad.lift.set(0);
    lifted = 0;
    if (Gestures.self != null) Gestures.self.sync();
  }

  /** The phone has turned dark or light. */
  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    if (pad != null) Style.phone(this, c);
  }

  @Override
  protected void onStart() {
    super.onStart();
    stopped = false;
    startedAt = SystemClock.uptimeMillis();
  }

  /** Called once another app covers the screen and its own opening motion is over. */
  @Override
  protected void onStop() {
    super.onStop();
    if (pad == null || self != this)
      return; /* after an install there are two of us for a moment, and the old one goes last: it must not speak for the
                 new one */
    stopped = true;
    named();
    synchronized (Scene.class) {
      Menu.clear();
      Edit.finish();
      Gallery.drop();
      Looks.drop();
      Style.settle();
    }
    modal();
    if (Library.listing) shutList();
    dropFind();
    Library.hidden();
    Soft.ask();
    Gestures g = Gestures.self;
    if (g != null) {
      g.stage.log("home covered");
      g.ui.post(g.stage::poke);
    }
  }

  @Override
  public void onEnterAnimationComplete() {
    settled = true;
    Gestures g = Gestures.self;
    if (g != null) {
      g.stage.log("system motion over");
      g.ui.post(g.stage::poke);
    }
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    main.removeCallbacks(ask0);
    if (pad == null) return;
    synchronized (Scene.class) {
      Edit.forget(pad);
      Looks.forget(pad);
      Menu.clear();
    }
    if (self == this) {
      self = null;
      front = false;
    }
    unregisterReceiver(tick);
    Lamp.deaf(torch);
  }

  /** Pressing home while already home goes to the first page, or closes the folder. */
  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    if (pad == null) return;
    Gestures g = Gestures.self;
    boolean ours = i.getBooleanExtra("ours", false);
    if (g != null && !ours)
      g.ui.post(() -> {
        g.control.close();
        g.stage.homeKey();
      });
    if (!ours && !stopped && SystemClock.uptimeMillis() - Math.max(startedAt, resumedAt) > 250) pad.homeAgain();
  } // coming back from an app, this arrives between "started" and "resumed"

  /**
   * Redraws the home screen; then runs once that picture is on its way to the screen. If the home screen is hidden,
   * that is right after it comes back.
   */
  static void redraw(Runnable then) {
    Home h = self;
    if (h != null)
      h.runOnUiThread(() -> {
        if (then != null) h.pad.getViewTreeObserver().registerFrameCommitCallback(then);
        h.pad.invalidate();
      });
  }

  void touch(MotionEvent e) { pad.onTouchEvent(e); }

  /** The cards cover this screen now: stop moving, there is nothing to see. */
  void freeze() {
    runOnUiThread(() -> {
      named();
      synchronized (Scene.class) {
        Menu.clear();
        Edit.finish();
        Gallery.drop();
        Looks.drop();
        Style.settle();
      }
      modal();
      if (Library.listing) shutList();
      dropFind();
      pad.still();
      pad.invalidate();
    });
  }

  /** Nothing of ours flies over it any more: the light on the glass may move again. */
  void lit() {
    runOnUiThread(() -> {
      if (pad != null) pad.light.on();
    });
  }

  /** Something of the search has changed. */
  static void found() {
    Home h = self;
    if (h != null)
      h.runOnUiThread(() -> {
        if (!Find.on) return;
        synchronized (Scene.class) { Find.again(); }
        h.pad.run();
      });
  }

  /** There is a new picture out of focus: the glass of the sheet wants it. */
  static void over() {
    Home h = self;
    if (h != null)
      h.runOnUiThread(() -> {
        if (Looks.up()) h.pad.run();
      });
  }

  static void move() {
    Home h = self;
    if (h != null) h.runOnUiThread(() -> h.pad.run());
  }

  static void refreshed() {
    Home h = self;
    if (h != null) h.runOnUiThread(() -> h.pad.refreshed());
  }

  void again() { runOnUiThread(pad::homeAgain); }

  private volatile float lifted;
  private final Runnable lifting = () -> pad.lift(lifted);

  void lift(float up) {
    float v = up <= 0 ? 0 : Math.min(1, up / 900);
    if (v == lifted) return;
    lifted = v;
    pad.removeCallbacks(lifting);
    pad.postOnAnimation(lifting);
  }

  // ---- the search field: Android's own text field, so every keyboard works; everything around it is drawn by Library
  // ----
  private EditText field;

  /** the one of the search, Find draws everything around it */
  private EditText ask;

  private EditText field(FrameLayout sheet, int l, int t, int w, int h, Consumer<String> typed, Runnable go) {
    EditText field = new EditText(this) {
      /** Moved to the middle it lies over the round x, which is not its own. */
      @Override
      public boolean onTouchEvent(MotionEvent e) {
        return (this != ask || Find.shift() == 0) && super.onTouchEvent(e);
      }
    };
    field.setContentDescription("Search");
    field.setBackground(null);
    field.setPadding(0, 0, 0, 0);
    field.setTextSize(TypedValue.COMPLEX_UNIT_PX, Library.FS);
    field.setTextColor(0xFFFFF7EC);
    field.setSingleLine();
    field.setGravity(Gravity.CENTER_VERTICAL);
    field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    field.setHighlightColor(0x55FF8A76);
    field.setImeOptions(
        EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    GradientDrawable cur = new GradientDrawable();
    cur.setColor(0xFFFF8A76);
    cur.setSize(5, 62);
    field.setTextCursorDrawable(cur);
    field.setVisibility(View.GONE);
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
    p.leftMargin = l;
    p.topMargin = t;
    sheet.addView(field, p);
    field.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(Editable e) { typed.accept(e.toString()); }
    });
    field.setOnEditorActionListener((v, a, e) -> {
      // The button of a keyboard on the screen says GO. A real key only says that it was pressed, and let go again
      boolean key = a == EditorInfo.IME_NULL && e != null && e.getAction() == KeyEvent.ACTION_UP;
      if ((a == EditorInfo.IME_ACTION_GO || key) && field.length() > 0) go.run();
      return true;
    });
    return field;
  }

  private void field(FrameLayout root, FrameLayout sheet) {
    int l = (int) (Library.FL + Library.TX);
    field = field(sheet, l, (int) Library.FT, (int) (Library.FR - Library.CANCEL) - l - 96, (int) Library.FH, s -> {
      if (Library.listing) {
        Library.search(s);
        pad.invalidate();
      }
    }, () -> pad.first());
    l = (int) (Find.SIDE + Find.IN);
    ask = field(sheet, l, 0, Scene.W - l - (int) (Find.SIDE + Find.OUT), (int) Find.FH,
        s
        -> {
          if (Find.on && !s.equals(Find.typed)) {
            synchronized (Scene.class) { Find.type(s); }
            late();
            pad.run();
          }
        },
        () -> {
          Find.Aim a = new Find.Aim();
          synchronized (Scene.class) {
            a.hit = Find.first();
            if (a.hit == null) return;
            Find.spot(a.at);
            a.what = a.hit.kind == Source.Hit.APP ? Find.ICON : Find.BODY;
            a.item = a.hit.kind == Source.Hit.APP ? a.hit.item : null;
          }
          if (a.hit.kind == Source.Hit.SET && Source.page(a.hit) == null) {
            keys(false);
            return;
          } /* the keyboard opens things, it never switches anything */
          act(a);
        });
    ask.setTextSize(TypedValue.COMPLEX_UNIT_PX, Find.FS);
    ask.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        | InputType.TYPE_TEXT_VARIATION_FILTER); /* a keyboard that corrects a name before it is found is no help */
    root.setOnApplyWindowInsetsListener((v, in) -> {
      int k = Size.up(in.getInsets(WindowInsets.Type.ime()).bottom);
      odd = k > Scene.H * .65f;
      if (odd) k = 0;
      if (k != Library.keys) {
        synchronized (Scene.class) {
          Library.keyboard(k);
          Find.keyboard(k);
        }
        pad.run();
      }
      boolean there = in.isVisible(WindowInsets.Type.ime()); /* not its height: one that floats has none */
      if (there) upped = true;
      else if (upped && Find.on && writing && Find.typed.isEmpty())
        shutFind(); /* the back gesture took the keyboard away: that was meant for all of it */
      return in;
    });
    root.setWindowInsetsAnimationCallback(
        new WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_STOP) {
          private boolean ime(WindowInsetsAnimation a) { return (a.getTypeMask() & WindowInsets.Type.ime()) != 0; }
          @Override
          public WindowInsetsAnimation.Bounds onStart(WindowInsetsAnimation a, WindowInsetsAnimation.Bounds b) {
            if (ime(a)) Find.riding = true;
            return b;
          }
          @Override
          public void onEnd(WindowInsetsAnimation a) {
            if (ime(a)) {
              Find.riding = false;
              pad.run();
            }
          }
          @Override
          public WindowInsets onProgress(WindowInsets in, List<WindowInsetsAnimation> l) {
            for (WindowInsetsAnimation a : l)
              if (ime(a) && Find.show.x > 0) {
                synchronized (Scene.class) {
                  Find.keys(odd ? 0 : Size.up(in.getInsets(WindowInsets.Type.ime()).bottom));
                  pad.place();
                }
                pad.run();
                break;
              }
            return in;
          }
        });
  }

  /**
   * Right after the touch is dealt with: talking to the keyboard takes a moment, and the drawing thread should not
   * have to wait for it.
   */
  private void keys(boolean show) { pad.post(() -> keysNow(show)); }

  private void keysNow(boolean show) {
    boolean find = Find.on;
    if (show && !Library.listing && !find) return;
    writing = show && find;
    EditText field = find ? ask : this.field;
    WindowInsetsController c = getWindow().getInsetsController();
    if (show) {
      field.setVisibility(View.VISIBLE);
      if (field.getTypeface() != Scene.med) field.setTypeface(Scene.med);
      field.requestFocus();
      c.show(WindowInsets.Type.ime());
    } else {
      c.hide(WindowInsets.Type.ime());
      this.field.clearFocus();
      ask.clearFocus();
    }
  }

  /** We have asked for the keyboard, for the search, and it has come. */
  private boolean writing, upped;

  /** A keyboard that floats or hides may say it covers the whole screen. Then we act as if there was none. */
  private boolean odd;

  /** The caret waits until the field has stopped moving. */
  private boolean caret;

  private void caret(boolean on) {
    caret = on;
    field.setCursorVisible(on);
    ask.setCursorVisible(on);
  }

  private void openList(boolean type) {
    field.setText("");
    caret(false);
    Library.show(type);
    modal();
    if (type) keys(true);
    else field.setVisibility(View.VISIBLE);
    pad.run();
  }

  private void shutList() {
    keys(false);
    field.setVisibility(View.GONE);
    synchronized (Scene.class) { Library.shut(); }
    caret(false);
    field.setText("");
    modal();
    pad.run();
  }

  // ---- search (Find) ----
  /** The page is being pulled down, or the capsule was tapped. */
  private void openFind(boolean type) {
    ask.setText("");
    caret(false);
    ask.setAlpha(0);
    ask.setVisibility(View.VISIBLE);
    writing = upped = false;
    synchronized (Scene.class) { Find.begin(); }
    int run = Find.run;
    Library.work.execute(() -> {
      if (Find.on && People.load(Gestures.real(this), run))
        runOnUiThread(() -> {
          synchronized (Scene.class) { Find.again(); }
          late();
          pad.run();
        });
    });
    if (type) landFind(0);
  }

  /** It stays open. */
  private void landFind(float v) {
    synchronized (Scene.class) { Find.go(v); }
    keys(true);
    modal();
    Log.i("HilariOS", "search open");
    pad.run();
  }

  private void shutFind() {
    if (!Find.on) return;
    pad.loose();
    synchronized (Scene.class) { Find.end(); }
    keys(false);
    ask.setVisibility(View.GONE);
    ask.setText("");
    caret(false);
    modal();
    Log.i("HilariOS", "search closed");
    pad.run();
  }

  /** Nobody sees it any more. */
  private void dropFind() {
    if (!Find.on && Find.show.x == 0) return;
    pad.loose();
    keys(false);
    if (Find.on) Log.i("HilariOS", "search closed");
    synchronized (Scene.class) { Find.drop(); }
    ask.setVisibility(View.GONE);
    ask.setText("");
    caret(false);
    modal();
    pad.run();
  }

  /**
   * What takes a moment to look up comes after the names: shortcuts of the one app, faces and numbers of the people.
   */
  private void late() {
    Scene.Item i;
    List<People.Person> who;
    int run;
    synchronized (Scene.class) {
      i = Find.wants();
      who = Find.strangers();
      run = Find.run;
    }
    if (i != null)
      Library.work.execute(() -> {
        List<Menu.Row> l = Menu.shortcuts(this, i, 3, () -> {
          RectF o = new RectF();
          synchronized (Scene.class) { Find.spot(o); }
          return o;
        });
        runOnUiThread(() -> {
          synchronized (Scene.class) { Find.shortcuts(i, l, run); }
          pad.run();
        });
      });
    if (!who.isEmpty())
      Library.work.execute(() -> {
        for (People.Person p : who)
          if (Find.on && run == Find.run) {
            Runnable there = People.more(Gestures.real(this), p);
            runOnUiThread(() -> {
              synchronized (Scene.class) {
                if (run != Find.run) return;
                there.run();
                Find.moved();
              }
              pad.run();
            });
          }
      });
  }

  /** What a tap in the search does. */
  private void act(Find.Aim a) {
    Source.Hit h = a.hit;
    switch (a.what) {
      case Find.CLEAR:
        ask.setText("");
        keys(true);
        return;
      case Find.FIELD:
        keys(true);
        return;
      case Find.MORE:
        synchronized (Scene.class) { Find.more(a.n); }
        late();
        Buzz.play(Buzz.TAP);
        pad.run();
        return;
      case Find.ICON:
        launch(a.item, a.at);
        return;
      case Find.SHORTCUT:
        a.row.go.run();
        return;
      case Find.SWITCH:
        synchronized (Scene.class) { Find.flip(h); }
        pad.run();
        return;
      case Find.WRITE:
        away(People.write(h.who), a.at);
        return;
      case Find.CALL:
        away(People.call(h.who), a.at);
        return;
      case Find.BODY:
        break;
      default:
        return;
    }
    if (h.kind == Source.Hit.PERSON) away(People.card(h.who), a.at);
    else if (h.kind == Source.Hit.SUM) {
      try {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("", h.sum.copy));
        Buzz.play(Buzz.TAP);
        synchronized (Scene.class) { Find.copied(); }
        pad.run();
      } catch (RuntimeException e) {
        Buzz.play(Buzz.NO);
      }
    } else if (h.kind == Source.Hit.OUT) {
      Scene.Item i = app(h.item);
      i.lib = true;
      i.go = Source.out(h, a.said);
      launch(i, a.at);
    } else {
      Scene.Item i = Source.page(h);
      if (i != null) {
        Library.used("set:" + h.key);
        launch(i, a.at);
      } /* no page: only the finger on its switch does anything */
    }
  }

  /** To another app, growing out of this place. */
  private void away(Intent n, RectF at) {
    ResolveInfo r = getPackageManager().resolveActivity(n, 0);
    Scene.Item of;
    synchronized (Scene.class) { of = r == null ? null : Library.any(r.activityInfo.packageName); }
    if (of != null) {
      Scene.Item i = app(of);
      i.lib = true;
      i.go = n;
      launch(i, at);
      return;
    }
    try {
      startActivity(n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (RuntimeException e) {
      Log.w("HilariOS", "nobody for it");
      Buzz.play(Buzz.NO);
    }
  }

  /** The back strips at the sides work here only while something is open. */
  void modal() {
    boolean m = Library.listing || Find.on || Scene.open != null && Scene.fold.to > 0 || Menu.up() || Edit.on
        || Gallery.up() || Looks.up();
    if (m == modal) return;
    modal = m;
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g::edges);
  }

  // ---- the name of a folder ----
  private EditText name;
  private Scene.Item renamed;
  private boolean typing;

  void rename(Scene.Item f) {
    if (name == null) {
      name = new EditText(this);
      name.setBackground(null);
      name.setPadding(0, 0, 0, 0);
      name.setTextSize(TypedValue.COMPLEX_UNIT_PX, 82);
      name.setTypeface(Scene.med);
      name.setTextColor(0xFFFFF7EC);
      name.setSingleLine();
      name.setGravity(Gravity.CENTER);
      name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
      name.setHighlightColor(0x55FF8A76);
      name.setTextCursorDrawable(field.getTextCursorDrawable());
      name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
      name.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI
          | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
      name.setOnEditorActionListener((v, a, e) -> {
        named();
        return true;
      });
      name.setOnApplyWindowInsetsListener((v, in) -> {
        boolean up = in.isVisible(WindowInsets.Type.ime());
        if (typing && !up) v.post(this::named);
        typing = up;
        return in;
      });
      ((FrameLayout) field.getParent()).addView(name, new FrameLayout.LayoutParams(840, 130));
    }
    renamed = f;
    FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) name.getLayoutParams();
    p.leftMargin = 120;
    synchronized (Scene.class) {
      p.topMargin = Math.round(Scene.titleY(f)) - 97;
      Scene.naming = true;
    }
    name.setLayoutParams(p);
    name.setText(f.label);
    name.setVisibility(View.VISIBLE);
    name.requestFocus();
    name.selectAll();
    getWindow().getInsetsController().show(
        WindowInsets.Type.ime() | WindowInsets.Type.statusBars()); /* HyperOS paints a white strip there otherwise */
    pad.run();
  }

  /** Done typing. */
  private void named() {
    Scene.Item f = renamed;
    if (f == null) return;
    renamed = null;
    getWindow().getInsetsController().hide(WindowInsets.Type.ime());
    name.clearFocus();
    name.setVisibility(View.GONE);
    synchronized (Scene.class) {
      Edit.rename(f, name.getText().toString());
      Scene.naming = false;
    }
    if (Edit.on) getWindow().getInsetsController().hide(WindowInsets.Type.statusBars());
    pad.run();
  }

  // ---- what can be done with an icon ----
  private boolean own(Scene.Item i) {
    if (i.cn == null) return false;
    try {
      return (getPackageManager().getApplicationInfo(i.cn.getPackageName(), 0).flags & ApplicationInfo.FLAG_SYSTEM) == 0
          && !i.cn.getPackageName().equals(getPackageName());
    } catch (PackageManager.NameNotFoundException e) {
      return false;
    }
  }

  private List<Menu.Row> rows(Scene.Item i) {
    List<Menu.Row> l = new ArrayList<>();
    if (i.lib) {
      if (Scene.onPages(i.cn.getPackageName()) == null)
        l.add(new Menu.Row("Add to Home Screen", Menu.ADD, false, () -> put(app(i))));
      share(l, i);
      if (own(i)) l.add(new Menu.Row("Delete App", Menu.DELETE, true, () -> delete(i)));
      return l;
    }
    if (i.type == Scene.FOLDER)
      l.add(new Menu.Row("Rename", Menu.RENAME, false, () -> {
        synchronized (Scene.class) {
          Edit.start(pad);
          pad.into(i);
        }
        rename(i);
      }));
    l.add(new Menu.Row("Edit Home Screen", Menu.EDIT, false, () -> {
      synchronized (Scene.class) { Edit.start(pad); }
    }));
    if (i.type == Scene.APP) share(l, i);
    l.add(new Menu.Row(i.type == Scene.APP ? "Remove App"
            : i.type == Scene.FOLDER       ? "Remove Folder"
                                           : "Remove Widget",
        Menu.REMOVE, true, () -> removing(i)));
    return l;
  }

  private void share(List<Menu.Row> l, Scene.Item i) {
    if (own(i))
      l.add(new Menu.Row("Share App", Menu.SHARE, false, () -> {
        try {
          startActivity(
              Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                       .setType("text/plain")
                                       .putExtra(Intent.EXTRA_TEXT,
                                           "https://play.google.com/store/apps/details?id=" + i.cn.getPackageName()),
                  null));
        } catch (Exception e) {
          Log.w("HilariOS", "share", e);
        }
      }));
  }

  /** Android's own picker: the app gets to read the one picture that is picked, and nothing else. */
  void pick() {
    try {
      startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICK);
    } catch (ActivityNotFoundException e) {
      Log.w("HilariOS", "no picker", e);
      Gallery.picked(null);
      Buzz.play(Buzz.NO);
    }
  }

  private static final int PICK = 7;

  @Override
  protected void onActivityResult(int n, int how, Intent i) {
    super.onActivityResult(n, how, i);
    if (n == PICK) Gallery.picked(how == RESULT_OK && i != null ? i.getData() : null);
  }

  private Scene.Item app(Scene.Item i) {
    Scene.Item o = new Scene.Item();
    o.cn = i.cn;
    o.label = i.label;
    o.icon = i.icon;
    o.text = Scene.text(i.label);
    return o;
  }

  private void put(Scene.Item i) {
    shutFind();
    synchronized (Scene.class) { pad.turn(Edit.add(pad, i)); }
  }

  /** Asks first. */
  void removing(Scene.Item i) {
    List<Menu.Row> l = new ArrayList<>();
    boolean app = i.type == Scene.APP, folder = i.type == Scene.FOLDER;
    l.add(new Menu.Row(app ? "Remove from Home Screen" : "Remove", 0, !app, () -> {
      synchronized (Scene.class) {
        Edit.start(pad);
        Edit.remove(i);
      }
    }));
    if (app && own(i)) l.add(new Menu.Row("Delete App", 0, true, () -> delete(i)));
    l.add(new Menu.Row("Cancel", 0, false, () -> {}));
    synchronized (Scene.class) {
      Menu.question(app || folder ? "Remove \u201C" + i.label + "\u201D?" : "Remove Widget?",
          app && i.cn == null ? "You can add it again with Edit."
              : app           ? "Removing from Home Screen will keep the app in your App Library."
              : folder        ? "Its apps stay in your App Library."
                              : "You can add it again with Edit.",
          l);
    }
    modal();
    pad.run();
  }

  /** Android itself asks once more before it removes an app. */
  private void delete(Scene.Item i) {
    try {
      startActivity(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", i.cn.getPackageName(), null)));
    } catch (Exception e) {
      Log.w("HilariOS", "delete", e);
    }
  }

  /** The button at the top left: another wallpaper, and widgets that are not on the home screen. */
  private void adding() {
    Store.soon(Gestures.real(this));
    List<Menu.Row> l = new ArrayList<>();
    l.add(new Menu.Row("Customize", Menu.LOOK, false, () -> {
      synchronized (Scene.class) { Looks.open(pad); }
      modal();
    }));
    l.add(new Menu.Row("Edit Wallpaper", Menu.WALL, false, () -> {
      synchronized (Scene.class) { Gallery.open(pad); }
    }));
    String[] n = {null, null, "Clock", "Date", "Battery", "Calendar", "Storage"};
    synchronized (Scene.class) {
      for (int t = Scene.CLOCK; t <= Scene.RINGS; t++)
        if (!Edit.has(t)) {
          int k = t;
          l.add(new Menu.Row("Add " + n[t], Menu.ADD, false, () -> put(Scene.make(this, k))));
        }
      if (!Edit.hasLamp()) l.add(new Menu.Row("Add Torch", Menu.ADD, false, () -> put(Scene.lamp())));
      RectF r = new RectF();
      Edit.button(1, r);
      Menu.show(null, r, l);
    }
    modal();
    pad.run();
  }

  /** One of an app's own shortcuts. The app grows out of its icon as always. */
  void shortcut(Scene.Item i, ShortcutInfo s, RectF at) {
    Gestures g = Gestures.self;
    boolean ours = g != null && g.on;
    ActivityOptions o = ours ? ActivityOptions.makeCustomAnimation(this, 0, 0) : ActivityOptions.makeBasic();
    if (ours) o.setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR);
    if (i.lib) Library.last = i;
    if (Find.on) keys(false);
    synchronized (Scene.class) { Menu.clear(); }
    modal();
    pad.still();
    if (ours) g.ui.postAtFrontOfQueue(() -> g.stage.open(i, at, 0));
    try {
      getSystemService(LauncherApps.class).startShortcut(s, null, o.toBundle());
    } catch (Exception e) {
      Log.e("HilariOS", "shortcut", e);
      if (ours) g.ui.post(g.stage::drop);
    }
  }

  /** Badges have changed. */
  static void counted() {
    Home h = self;
    if (!front) synchronized (Scene.class) {
        Scene.calm();
      }
    if (h != null) h.runOnUiThread(() -> h.pad.run());
  }

  void launch(Scene.Item i, RectF at) {
    if (i.lib) Library.last = i;
    if (i.cn == null && i.go == null) {
      Lamp.flip(this);
      return;
    }
    Intent n = (i.go != null ? new Intent(i.go)
                             : new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(i.cn));
    Gestures g = Gestures.self;
    n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
        | (g == null || i.go != null ? Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED : g.how(i.cn.getPackageName()))
        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    boolean ours = g != null && g.on && i.icon != null;
    ActivityOptions o = ours ? ActivityOptions.makeCustomAnimation(this, 0, 0)
                             : ActivityOptions.makeScaleUpAnimation(
                                   pad, Size.px(at.left), Size.px(at.top), Size.px(at.width()), Size.px(at.height()));
    if (ours)
      o.setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR); // an animated icon would hold the app back;
                                                                            // our own sheet hides it anyway
    Runnable go = () -> {
      try {
        startActivity(n, o.toBundle());
      } catch (Exception e) {
        if (i.go != null)
          Log.e("HilariOS",
              "launch: " + e.getClass().getSimpleName()); /* what was typed or a number may be in its text */
        else Log.e("HilariOS", "launch", e);
        if (ours) g.ui.post(g.stage::drop);
      }
    };
    if (Library.listing || Find.on) keys(false);
    if (!ours) {
      go.run();
      if (i.lib) i.go = null;
      return;
    }
    float press = Scene.cl(i.press.x);
    pad.still();
    g.ui.postAtFrontOfQueue(() -> g.stage.open(i, at, press));
    go.run();
    if (i.lib) i.go = null; // both at once: every millisecond the app starts earlier, it is there earlier
  }

  final class Pad extends View implements Choreographer.FrameCallback {
    private final Spring page = new Spring(.46f, .92f);
    private Scene.Item hit;
    private final RectF hr = new RectF();
    private float x0, y0, p0;
    private boolean drag, moved, running;
    private long last;
    private VelocityTracker vt;
    private final float slop = Size.in(ViewConfiguration.get(getContext()).getScaledTouchSlop());

    Pad(Context c) {
      super(c);
      setHapticFeedbackEnabled(true);
      light = new Light(this);
    }

    final Light light;

    /** The light waits: a frame has enough to do. */
    boolean moving() { return running || drag; }

    /** The dock feels the finger, also while it slides along. */
    private void feel(MotionEvent e) {
      int a = e.getActionMasked();
      float x = e.getX(), y = e.getY();
      if (a == MotionEvent.ACTION_DOWN && Glass.onDock(x, y, 0) && Scene.open == null && !Library.listing && !Find.on
          && !Library.here() && !Menu.up() && !Edit.on) {
        Scene.feel.to = 1;
        Scene.feelX = x;
        Scene.feelY = y;
        run();
      } else if (Scene.feel.to == 1) {
        if (a == MotionEvent.ACTION_MOVE && Glass.onDock(x, y, 60)) {
          Scene.feelX = x;
          Scene.feelY = y;
        } else {
          Scene.feel.to = 0;
        }
        run();
      }
    }

    /** 0 = at rest, 1 = pushed back as far as it goes by a swipe up. */
    private final Spring lift = new Spring(.12f, 1);

    void lift(float v) {
      lift.tune(v > 0 ? .10f : .38f, v > 0 ? 1 : .80f);
      lift.to = v;
      run();
    }

    @Override
    protected void onDraw(Canvas c) {
      Scene.draw(c, lift.x, Scene.flying);
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
      super.onWindowVisibilityChanged(v);
      Gestures g = Gestures.self;
      if (v == GONE && g != null) g.ui.post(g.stage::vacated);
    }

    /** Everything has come to rest: make the blurred pictures for the next motion. */
    final Runnable blur = Soft::ask;

    /** The capsule says Search again a moment after the pages have stopped. */
    private boolean naming;
    private final Runnable named = () -> {
      naming = false;
      Scene.pill.to = 1;
      run();
    };

    private void counts() {
      removeCallbacks(named);
      naming = false;
      Scene.pill.to = 0;
    }

    /** Tells the test scripts which page is in view; 0 = the library. */
    private int told = -1;

    void where() {
      int p = Library.here() ? 0 : Math.round(Scene.pageX / Scene.W) + 1;
      if (p != told) Log.i("HilariOS", "page " + (told = p));
    }

    @Override
    protected void onDetachedFromWindow() {
      super.onDetachedFromWindow();
      Choreographer.getInstance().removeFrameCallback(this);
      running = false;
    }

    /** An app is about to cover the home screen: stop animating underneath it. */
    void still() {
      light.off();
      Scene.feel.set(0);
      synchronized (Scene.class) { Menu.clear(); }
      removeCallbacks(named);
      naming = false;
      if (Scene.pill.x != 1) Scene.stamp++;
      Scene.pill.set(1);
      if (hit != null) hit.press.set(0);
      hit = null;
      lift.set(0);
      lifted = 0;
      for (Scene.Item i : fading)
        i.press.set(0);
      fading.clear();
      synchronized (Scene.class) {
        page.set(page.to);
        Scene.pageX = page.x;
        Library.still();
        Find.still();
        if (!Scene.fold.rest(.0015f)) return;
      }
      Choreographer.getInstance().removeFrameCallback(this);
      running = false;
    }

    /** An app that is still flying home has to go along with the page. */
    private void along() {
      Gestures g;
      if (Scene.flying != null && (g = Gestures.self) != null) g.ui.post(g.stage::poke);
    }

    void run() {
      removeCallbacks(blur);
      if (!running) {
        running = true;
        last = 0;
        Choreographer.getInstance().postFrameCallback(this);
      }
    }

    @Override
    public void doFrame(long t) {
      float dt = last == 0 ? 1 / 120f : Math.min(.04f, (t - last) / 1e9f);
      last = t;
      lift.step(dt);
      boolean busy = !lift.rest(.0008f);
      if (Scene.feel.to != Scene.feel.x || Scene.feel.v != 0) {
        Scene.feel.step(dt);
        busy |= !Scene.feel.rest(.004f);
      }
      synchronized (Scene.class) {
        if (!drag) {
          page.step(dt);
          busy |= !page.rest(.4f);
          Scene.pageX = page.x;
        }
        if (Scene.pill.x != Scene.pill.to || Scene.pill.v != 0) {
          Scene.pill.step(dt);
          busy |= !Scene.pill.rest(.004f);
          Scene.stamp++;
        }
        if (Scene.pill.to == 0 && !drag && page.x == page.to && !naming && !Edit.on) {
          naming = true;
          postDelayed(named, 700);
        }
        busy |= Library.step(dt) | Find.step(dt) | Edit.step(dt) | Menu.step(dt) | Scene.pops(dt) | Gallery.step(dt)
            | Looks.step(dt) | Style.step(dt);
        if (!drag && page.x == page.to) {
          int gone = Edit.tidy();
          if (gone > 0) {
            page.set(page.to - gone * Scene.W);
            Scene.pageX = page.x;
          }
        }
        if (Library.listing && !caret && Library.list.x > .985f
            || Find.on && !caret && Find.show.x > .97f && Find.show.to == 1)
          caret(true);
        if (Find.on) {
          place();
          boolean line = caret && !(Find.hinted() && ask.getSelectionEnd() == ask.length());
          if (line != ask.isCursorVisible()) ask.setCursorVisible(line);
        }
        Scene.fold.step(dt);
        if (!Scene.fold.rest(.0015f)) busy = true;
        else if (Scene.fold.to == 0) Scene.open = null;
      }
      if (hit != null) {
        hit.press.step(dt);
        busy |= !hit.press.rest(.004f);
        if (!busy && hit.press.to == 0) hit = null;
      }
      for (Scene.Item i : fading)
        i.press.step(dt);
      fading.removeIf(i -> i.press.rest(.004f));
      busy |= !fading.isEmpty();
      invalidate();
      if (busy) Choreographer.getInstance().postFrameCallback(this);
      else {
        running = false;
        removeCallbacks(blur);
        postDelayed(blur, 60);
        where();
      }
    }

    private final RectF fr = new RectF();
    private final List<Scene.Item> fading = new ArrayList<>();

    private void warm(boolean on) {
      Gestures g = Gestures.self;
      Scene.Item i = inner != null ? inner : hit;
      if (g != null && g.on)
        g.ui.post(() -> {
          if (on) g.stage.warm(i);
          else g.stage.cool();
        });
    }

    /**
     * Blurs what is behind the icon under the finger, but only once the finger has stayed a moment: most touches turn
     * into a swipe to the next page, which needs the graphics chip for itself.
     */
    private Runnable soon;

    private void soon(Runnable r) {
      soon = () -> {
        soon = null;
        r.run();
      };
      postDelayed(soon, 45);
    }

    private void let() {
      disarm();
      if (soon != null) removeCallbacks(soon);
      if (hit != null) {
        hit.press.to = 0;
        if (!fading.contains(hit)) fading.add(hit);
        hit = null;
        run();
      }
    }

    // ---- holding an icon ----
    /**
     * Where the held icon is; the finger that opened the menu is still down; this touch belongs to the menu; the icon
     * whose minus is under the finger.
     */
    private final RectF spot = new RectF();
    private boolean menuDown, inMenu;
    private Scene.Item minus;
    private float px, py;

    private Scene.Item aimed() {
      Scene.Item i = inner != null ? inner : hit;
      return i == null || moved || hitOf != Scene.built || i.lib && i.type == Scene.FOLDER ? null : i;
    }

    private final Runnable look = () -> {
      Scene.Item i = aimed();
      if (i != null) Menu.look(Home.this, i);
    }
    , rise = () -> {
      synchronized (Scene.class) {
        Scene.Item i = aimed();
        if (i != null) {
          if (hit != null) hit.press.to = 0;
          Menu.rise(i, spot);
          run();
        }
      }
    }
    , hold = this::hold, bare = () -> {
      synchronized (Scene.class) {
        if (moved || !this.tracking || Scene.open != null) return;
        moved = true;
        Buzz.play(Buzz.FIRM);
        Edit.start(this);
      }
    }
    , grab = () -> {
      synchronized (Scene.class) {
        if (hit == null || moved || !Edit.on) return;
        Buzz.play(Buzz.GRIP);
        Edit.take(hit, spot, px, py);
        hit = null;
      }
    };

    private void arm() {
      postDelayed(look, 150);
      postDelayed(rise, 370);
      postDelayed(hold, 490);
    }

    private void disarm() {
      for (Runnable r : new Runnable[] {look, rise, hold, bare, grab})
        removeCallbacks(r);
      Menu.sink();
    }

    private void hold() {
      Scene.Item o;
      synchronized (Scene.class) { o = aimed(); }
      if (o == null) return;
      List<Menu.Row> l = rows(o);
      synchronized (Scene.class) {
        Scene.Item i = aimed();
        if (i != o) return;
        Buzz.play(Buzz.GRIP);
        warm(false);
        let();
        inner = null;
        moved = menuDown = true;
        if (Library.listing || Find.on) keys(false);
        Menu.show(i, spot, l);
        Log.i("HilariOS", "menu open");
        modal();
        run();
      }
    }

    void tick() { Buzz.play(Buzz.TICK); }

    void tap() { Buzz.play(Buzz.TAP); }

    void turn(int p) {
      page.to = Math.max(0, p) * Scene.W;
      run();
    }

    void editing(boolean on) {
      WindowInsetsController c = getWindow().getInsetsController();
      if (on || Gallery.up()) c.hide(WindowInsets.Type.statusBars());
      else c.show(WindowInsets.Type.statusBars());
      modal();
      Gestures g = Gestures.self;
      if (g != null) g.ui.post(g::edges);
    }

    void into(Scene.Item f) {
      Library.sheet.to(0);
      Scene.open = f;
      Scene.fold.to = 1;
      Library.fit();
      Soft.ask(f);
      modal();
      run();
    }

    /** True if this touch was for the menu or for an icon in the hand. */
    private boolean held(MotionEvent e, float x, float y) {
      int a = e.getActionMasked();
      boolean end = a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL;
      px = x;
      py = y;
      if (a == MotionEvent.ACTION_DOWN) {
        menuDown = false;
        inMenu = Menu.up();
      }
      if (inMenu) {
        if (a == MotionEvent.ACTION_UP) {
          Runnable go = Menu.let(x, y);
          modal();
          if (go != null) post(go);
        } else if (end) Menu.lift();
        else if (Menu.touch(x, y) && a == MotionEvent.ACTION_MOVE) tick();
        run();
        return true;
      }
      if (menuDown) {
        if (end) menuDown = false;
        else if (Math.hypot(x - x0, y - y0) > 34 && Menu.of() != null && !Menu.of().lib) {
          Scene.Item i = Menu.of();
          menuDown = false;
          RectF from = Menu.risen();
          Menu.close();
          Edit.start(this);
          Edit.take(i, from, x, y);
          modal();
        }
        return true;
      }
      if (Edit.held == null) return false;
      if (a == MotionEvent.ACTION_CANCEL) Edit.cancel();
      else if (end) Edit.drop();
      else Edit.drag(x, y);
      return true;
    }

    /** A tap that the corner of the control centre has caught while everything shakes. */
    void corner(float x, float y) {
      synchronized (Scene.class) {
        if (Gallery.up()) Gallery.corner(x, y);
        else if (Edit.on && Scene.ready) {
          tapped(x, y, null);
          run();
        }
      }
    }

    /**
     * A pull down that began just below the status bar, on the right: the finger wants the control centre, not the
     * messages. From then on it gets everything this finger does.
     */
    private boolean handed;

    private boolean hand(MotionEvent e, float x, float y) {
      Gestures g = Gestures.self;
      if (g == null || !g.on) return false;
      int a = e.getActionMasked();
      if (a == MotionEvent.ACTION_DOWN) handed = false;
      if (!handed) {
        if (a != MotionEvent.ACTION_MOVE && (a != MotionEvent.ACTION_UP || y - y0 < 60) || moved || Edit.on || Menu.up()
            || Scene.open != null || Library.listing || Find.on || x0 < Scene.W / 2f || y0 > 250
            || Math.hypot(x - x0, y - y0) < slop || y - y0 < Math.abs(x - x0))
          return false;
        handed = moved = true;
        let();
        warm(false);
        float u = x0, v = y0;
        MotionEvent k = MotionEvent.obtain(e);
        g.ui.post(() -> {
          g.control.adopt(u, v, k);
          k.recycle();
        });
        if (a == MotionEvent.ACTION_UP) handed = false;
        return true;
      }
      MotionEvent k = MotionEvent.obtain(e);
      g.ui.post(() -> {
        g.control.touch(k);
        k.recycle();
      });
      if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) handed = false;
      return true;
    }

    /** A tap while everything shakes. */
    private void tapped(float x, float y, Scene.Item i) {
      int b = Edit.button(x, y);
      if (b == 1) adding();
      else if (b == 2) Edit.finish();
      else if (minus != null) removing(minus);
      else if (Edit.onTitle(x, y)) rename(Scene.open);
      else if (i != null) {
        if (i.type == Scene.FOLDER) into(i);
      } else if (Scene.open != null) close();
      else Edit.finish();
    }

    void close() {
      Scene.fold.to = 0;
      modal();
      run();
    }

    void homeAgain() {
      synchronized (Scene.class) { again(); }
    }

    private void again() {
      stop();
      named();
      if (Gallery.up()) {
        Gallery.close();
        return;
      }
      if (Looks.up()) {
        Looks.close();
        return;
      }
      if (Menu.up()) {
        Menu.close();
        modal();
      }
      if (Edit.on) {
        if (Scene.open != null) close();
        Edit.finish();
      } else if (Find.on) shutFind();
      else if (Library.listing) shutList();
      else if (Scene.open != null) close();
      else {
        if (page.to != 0) counts();
        page.to = 0;
      }
      run();
    }

    void back() {
      synchronized (Scene.class) { goBack(); }
    }

    private void goBack() {
      if (Gallery.up()) Gallery.close();
      else if (Looks.up()) Looks.close();
      else if (renamed != null) named();
      else if (Menu.up()) {
        Menu.close();
        modal();
        run();
      } else if (Edit.on && Scene.open == null) Edit.finish();
      else if (Find.on) shutFind();
      else if (Library.listing) shutList();
      else if (Scene.open != null) close();
      else if (Library.here()) {
        counts();
        page.to = (Scene.pages.size() - 1) * Scene.W;
        run();
      }
    }

    /** Return on the keyboard opens the best match. */
    void first() {
      Scene.Item i;
      synchronized (Scene.class) {
        if (Library.rows.isEmpty()) return;
        i = Library.rows.get(0);
        Library.lines.to(0);
        Library.lineIcon(0, hr);
      }
      launch(i, new RectF(hr));
    }

    private int last() { return Scene.pages.size() - (Library.ready && !Edit.on ? 0 : 1); }

    private Scene.Item at(float x, float y) {
      if (Scene.open != null) {
        for (int n = 0; n < Scene.open.kids.size(); n++) {
          Scene.inSheet(Scene.open, n, hr);
          RectF s = new RectF();
          Scene.sheet(Scene.open, s);
          if (!s.contains(x, y)) return null;
          if (x > hr.left - 40 && x < hr.right + 40 && y > hr.top - 20 && y < hr.bottom + 60)
            return Scene.open.kids.get(n);
        }
        return null;
      }
      int p = Math.round(Scene.pageX / Scene.W);
      boolean lib = Library.here();
      if (lib && y < Library.LT) return null;
      if (!lib)
        for (Scene.Item i : Scene.dock) {
          Scene.place(i, 0, hr);
          if (near(x, y)) return i;
        }
      if (p < 0 || p >= Scene.pages.size() && !lib) return null;
      for (Scene.Item i : lib ? Library.groups : Scene.pages.get(p)) {
        Scene.place(i, p, hr);
        if (near(x, y)) {
          if (i.type == Scene.FOLDER && !Edit.on) {
            RectF t = new RectF(hr), k = new RectF();
            for (int n = 0; n < Math.min(i.kids.size(), i.kids.size() > 4 ? 3 : 4); n++) {
              Scene.inTile(t, n, i.kids.size(), k);
              if (k.contains(x, y)) {
                hr.set(k);
                inner = i.kids.get(n);
              }
            }
          }
          return i;
        }
      }
      return null;
    }

    private Scene.Item inner;

    private boolean near(float x, float y) {
      return x > hr.left - 30 && x < hr.right + 30 && y > hr.top - 15 && y < hr.bottom + 45;
    }

    /**
     * One finger at a time, and only if it came down when everything was ready. The lock keeps installs from replacing
     * the icons under it.
     */
    private boolean tracking;
    private int hitOf;

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      int a = e.getActionMasked();
      if (a == MotionEvent.ACTION_DOWN) {
        tracking = Scene.ready;
        hitOf = Scene.built;
      }
      if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_UP) light.touch();
      if (!tracking) return true;
      if (Gallery.up()) {
        synchronized (Scene.class) { Gallery.touch(e); }
        return true;
      }
      synchronized (Scene.class) {
        if (Looks.mine(e)) {
          Looks.touch(e);
          return true;
        }
      }
      feel(e);
      synchronized (Scene.class) {
        if (a != MotionEvent.ACTION_POINTER_DOWN) {
          if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) tracking = false;
          return touched(e);
        }
        tracking = false;
        MotionEvent c = MotionEvent.obtain(e);
        c.setAction(MotionEvent.ACTION_CANCEL);
        try {
          return touched(c);
        } finally {
          c.recycle();
        }
      }
    }

    /**
     * Something else comes first (another app, a call, the home key): a touch that is still going on ends here, and
     * nothing it was waiting for happens any more.
     */
    void stop() {
      if (Scene.feel.to != 0) {
        Scene.feel.to = 0;
        run();
      }
      synchronized (Scene.class) {
        Looks.cancel();
        if (tracking) {
          tracking = false;
          long t = SystemClock.uptimeMillis();
          MotionEvent c = MotionEvent.obtain(t, t, MotionEvent.ACTION_CANCEL, 0, 0, 0);
          try {
            touched(c);
          } finally {
            c.recycle();
          }
        }
        disarm();
        if (Edit.held != null) Edit.cancel();
      }
    }

    /** Apps came or went: whatever the finger is on may no longer exist. */
    void refreshed() {
      modal();
      if (Find.on) synchronized (Scene.class) {
          Find.again();
        }
      run();
    }

    private boolean touched(MotionEvent e) {
      if (!Scene.ready) return true;
      float x = e.getX(), y = e.getY();
      if (renamed != null) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) named();
        return true;
      }
      if (held(e, x, y)) return true;
      if (hand(e, x, y)) return true;
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        inList = Library.listing;
        inFind = Find.on || Find.show.x > .35f; /* still closing: nobody can aim at what lies behind it yet */
        pulling = false;
      }
      if (inFind) {
        findTouch(e);
        return true;
      }
      if (inList) {
        listTouch(e);
        return true;
      }
      if (pulling) {
        pull(e, x, y);
        return true;
      }
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          let();
          soon = null;
          inner = null;
          up = null;
          if (vt != null) vt.recycle();
          vt = VelocityTracker.obtain();
          vt.addMovement(e);
          x0 = x;
          y0 = y;
          moved = false;
          Scroll s = Scene.open != null ? Library.sheet : Library.here() ? Library.grid : null;
          if (s != null && s.moving()) {
            synchronized (Scene.class) { s.grab(); }
            up = s;
            moved = true;
            ly = y;
            p0 = Scene.pageX;
            run();
            return true;
          } // a finger stops the gliding
          hit = at(x, y);
          spot.set(hr);
          if (Edit.on) {
            minus = Edit.button(x, y) > 0 ? null : Edit.minusAt(x, y);
            if (hit != null && minus == null && Edit.button(x, y) == 0) postDelayed(grab, 130);
          } else if (hit != null) {
            arm();
            hit.press.to = 1;
            if (hit.type == Scene.APP && hit.cn != null || inner != null) {
              warm(true);
              Scene.Item k = inner != null ? inner : hit;
              soon(() -> Soft.less(k));
            } else if (hit.type == Scene.FOLDER) {
              Scene.Item k = hit;
              soon(() -> Soft.ask(k));
            }
          } else if (Scene.open == null && !Library.here() && !Scene.onPill(x, y)) postDelayed(bare, 620);
          if (Scene.open == null && Math.abs(page.v) > 60) {
            drag = true;
            counts();
            moved = true;
            let();
          }
          p0 = Scene.pageX;
          run();
          return true;
        case MotionEvent.ACTION_MOVE:
          vt.addMovement(e);
          if (!moved && Math.hypot(x - x0, y - y0) > slop) {
            moved = true;
            let();
            warm(false);
            if (Scene.open == null && Math.abs(x - x0) > Math.abs(y - y0)) {
              drag = true;
              counts();
              x0 = x;
              p0 = Scene.pageX;
              run();
            } else if (Scene.open == null && !Library.here() && Library.ready && !Edit.on && y > y0 && y0 > 250
                && page.x == page.to) {
              pulling = true;
              past = false;
              ly = y;
              openFind(false);
              pull(e, x, y);
              return true;
            } else if (Scene.open != null ? Library.sheet.max > 0 : Library.here()) {
              up = Scene.open != null ? Library.sheet : Library.grid;
              synchronized (Scene.class) { up.grab(); }
              ly = y;
            }
          }
          if (up != null) {
            synchronized (Scene.class) {
              up.drag(y - ly);
              Scene.stamp++;
            }
            ly = y;
            invalidate();
            along();
            return true;
          }
          if (drag) {
            float w = p0 - (x - x0), max = last() * Scene.W;
            Scene.pageX = w < 0 ? -band(-w) : w > max ? max + band(w - max) : w;
            invalidate();
            along();
          }
          return true;
        case MotionEvent.ACTION_CANCEL:
          let();
          warm(false);
          if (up != null) {
            synchronized (Scene.class) { up.fling(0); }
            up = null;
            run();
          }
          if (drag) {
            drag = false;
            page.x = Scene.pageX;
            page.v = 0;
            page.to = Math.max(0, Math.min(last(), Math.round(Scene.pageX / Scene.W))) * Scene.W;
            run();
          }
          return true;
        case MotionEvent.ACTION_UP:
          vt.addMovement(e);
          vt.computeCurrentVelocity(1000, 9000);
          float vx = vt.getXVelocity(), vy = vt.getYVelocity();
          if (drag) {
            drag = false;
            page.x = Scene.pageX;
            page.v = -vx * give();
            float aim = Scene.pageX - vx * .18f;
            int from = Math.round(p0 / Scene.W), to = Math.max(from - 1, Math.min(from + 1, Math.round(aim / Scene.W)));
            page.to = Math.max(0, Math.min(last(), to)) * Scene.W;
            run();
            return true;
          }
          if (up != null) {
            boolean pull = up == Library.grid && up.top && up.y < -70;
            synchronized (Scene.class) { up.fling(vy); }
            up = null;
            if (pull) openList(false);
            run();
            return true;
          }
          if (moved) {
            if (Scene.open == null && !Library.here() && y0 <= 250 && vy > 900 && y - y0 > 120) notifications();
            return true;
          }
          Scene.Item i = hit;
          let();
          if (Edit.on) {
            tapped(x, y, i);
            return true;
          }
          if (i != null && hitOf != Scene.built) return true;
          if (i == null) {
            if (Scene.open != null) close();
            else if (Library.here() ? Library.fielded(x, y) : Library.ready && Scene.onPill(x, y)) {
              if (Library.here()) openList(true);
              else openFind(true);
            }
            return true;
          }
          if (i.type == Scene.FOLDER && inner == null) {
            if (soon != null) soon.run();
            synchronized (Scene.class) {
              Library.sheet.to(0);
              Scene.open = i;
              Scene.fold.to = 1;
              Library.fit();
            }
            modal();
            run();
          } else if (inner != null) open(inner, new RectF(hr));
          else if (i.type == Scene.APP) open(i, new RectF(hr));
          else if (i.cn != null || i.go != null) open(i, new RectF(hr));
          return true;
      }
      return true;
    }

    // ---- search ----
    /** Android's own text field goes exactly where Find draws its glass. */
    void place() {
      Find.field(fr);
      ask.setTranslationY(fr.top);
      ask.setTranslationX(Find.shift());
      ask.setAlpha(Find.solid() * (1 - .3f * Scene.cl(Menu.open.x)));
    }

    /** The search is closing, whatever the finger is doing: the rest of this touch belongs to nobody. */
    void loose() {
      if (pulling) inFind = true;
      pulling = pushing = past = false;
      aim = null;
      up = null;
      let();
    }

    /**
     * This touch belongs to the search; it is pulling the page down; far enough for the search to stay; it is pushing
     * the search away again.
     */
    private boolean inFind, pulling, past, pushing;
    private Find.Aim aim;

    /**
     * The page follows the finger. As soon as it has come far enough the phone says so, and the keyboard is already on
     * its way.
     */
    private void pull(MotionEvent e, float x, float y) {
      int a = e.getActionMasked();
      vt.addMovement(e);
      float p = (y - ly) / Find.PULL;
      if (a == MotionEvent.ACTION_MOVE) {
        synchronized (Scene.class) { Find.pull(p); }
        boolean now = p > (past ? Find.OVER - .13f : Find.OVER);
        if (now != past) {
          past = now;
          Buzz.play(Buzz.TICK);
          keys(now);
        }
        run();
        return;
      }
      if (a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL) return;
      pulling = false;
      vt.computeCurrentVelocity(1000, 9000);
      float vy = vt.getYVelocity();
      if (a == MotionEvent.ACTION_UP && (past ? vy > -700 : vy > 900 && p > .08f)) {
        if (!past) Buzz.play(Buzz.TICK);
        landFind(vy / Find.PULL);
      } else shutFind();
    }

    private void findTouch(MotionEvent e) {
      float x = e.getX(), y = e.getY();
      int a = e.getActionMasked();
      if (!Find.on) return;
      switch (a) {
        case MotionEvent.ACTION_DOWN:
          let();
          inner = null;
          if (vt != null) vt.recycle();
          vt = VelocityTracker.obtain();
          vt.addMovement(e);
          x0 = x;
          y0 = ly = y;
          moved = pushing = false;
          up = null;
          aim = null;
          if (Find.page.moving()) {
            Find.page.grab();
            up = Find.page;
            moved = true;
          } else {
            aim = Find.aim(x, y);
            if (aim.what == Find.ICON) {
              hit = aim.item;
              hit.press.to = 1;
              spot.set(aim.at);
              arm();
              warm(true);
            } else if (aim.what == Find.BODY) Find.press(aim.hit);
            else if (aim.what == Find.SHORTCUT) Find.chip(aim.n);
          }
          run();
          return;
        case MotionEvent.ACTION_MOVE:
          vt.addMovement(e);
          if (!moved && Math.hypot(x - x0, y - y0) > slop) {
            moved = true;
            let();
            Find.press(null);
            Find.chip(-1);
            warm(false);
            ly = y;
            if (Math.abs(y - y0) > Math.abs(x - x0)) {
              if (Find.typed.isEmpty() && y < y0) pushing = true;
              else if (!Find.typed.isEmpty()) {
                keys(false);
                up = Find.page;
                up.grab();
              }
            }
          }
          if (pushing) {
            Find.pull(1 - Math.max(0, ly - y) / Find.PULL);
            run();
          } else if (up != null) {
            up.drag(y - ly);
            Scene.stamp++;
            ly = y;
            invalidate();
          }
          return;
        case MotionEvent.ACTION_CANCEL:
        case MotionEvent.ACTION_UP:
          boolean done = a == MotionEvent.ACTION_UP;
          vt.addMovement(e);
          vt.computeCurrentVelocity(1000, 9000);
          float vy = vt.getYVelocity();
          Find.press(null);
          Find.chip(-1);
          let();
          if (pushing) {
            pushing = false;
            if (done && (vy < -700 || Find.show.x < 1 - Find.OVER && vy < 500)) {
              Find.show.v = vy / Find.PULL;
              shutFind();
            } else Find.go(vy / Find.PULL);
            run();
            return;
          }
          if (up != null) {
            up.fling(done ? vy : 0);
            up = null;
            aim = null;
            run();
            return;
          }
          Find.Aim t = aim;
          aim = null;
          if (!done || moved || t == null || !Find.same(t, x0, y0)) {
            warm(false);
            return;
          }
          if (Find.beside(t)) {
            warm(false);
            shutFind();
            return;
          }
          if (t.what == Find.ICON) {
            if (hitOf == Scene.built) open(t.item, t.at);
          } else
            post(() -> {
              if (Find.on) act(t);
            }); /* outside of the lock: it asks Android things */
          run();
      }
    }

    /** What the finger is scrolling up or down. */
    private Scroll up;
    private float ly;
    private boolean inList;
    private int mark = -1;

    /** The alphabetical list: scroll, letters at the edge, search field, Cancel, or an app. */
    private void listTouch(MotionEvent e) {
      float x = e.getX(), y = e.getY();
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          let();
          if (vt != null) vt.recycle();
          vt = VelocityTracker.obtain();
          vt.addMovement(e);
          x0 = x;
          y0 = ly = y;
          moved = false;
          up = null;
          mark = Library.mark(x, y, false);
          if (mark >= 0) {
            letter(mark);
            return;
          }
          synchronized (Scene.class) {
            if (Library.lines.moving()) {
              Library.lines.grab();
              up = Library.lines;
              moved = true;
            } else {
              int n = x < Scene.W - 84 ? Library.line(y) : -1;
              if (n >= 0) {
                hit = Library.rows.get(n);
                hit.press.to = 1;
                inner = null;
                Library.lineIcon(n, spot);
                arm();
              }
            }
          }
          if (hit != null) warm(true);
          run();
          return;
        case MotionEvent.ACTION_MOVE:
          vt.addMovement(e);
          if (mark >= 0) {
            int n = Library.mark(x, y, true);
            if (n >= 0 && n != mark) letter(mark = n);
            return;
          }
          if (!moved && Math.hypot(x - x0, y - y0) > slop) {
            moved = true;
            let();
            warm(false);
            if (y0 > Library.LT - 20) {
              keys(false);
              up = Library.lines;
              synchronized (Scene.class) { up.grab(); }
              ly = y;
            }
          }
          if (up != null) {
            synchronized (Scene.class) {
              up.drag(y - ly);
              Scene.stamp++;
            }
            ly = y;
            invalidate();
          }
          return;
        case MotionEvent.ACTION_CANCEL:
        case MotionEvent.ACTION_UP:
          boolean done = e.getActionMasked() == MotionEvent.ACTION_UP;
          vt.addMovement(e);
          vt.computeCurrentVelocity(1000, 9000);
          if (mark >= 0) {
            mark = -1;
            return;
          }
          Scene.Item i = hitOf == Scene.built ? hit : null;
          let();
          if (up != null) {
            boolean pull = done && up.top && up.y < -170;
            synchronized (Scene.class) { up.fling(done ? vt.getYVelocity() : 0); }
            up = null;
            if (pull) shutList();
            run();
            return;
          }
          if (!done || moved || !Library.listing) {
            warm(false);
            return;
          }
          if (Library.fielded(x, y)) {
            if (x > Library.FR - Library.CANCEL) shutList();
            else {
              if (field.length() > 0 && x > Library.FR - Library.CANCEL - 120) field.setText("");
              keys(true);
            }
          } else if (i != null) {
            synchronized (Scene.class) {
              int n = Library.rows.indexOf(i);
              if (n < 0) return;
              Library.lineIcon(n, hr);
            }
            open(i, new RectF(hr));
          }
      }
    }

    /** Opens it as soon as the touch is over, without holding up the drawing thread. */
    /**
     * At the very front: letting go also asks for a new picture of the home screen, and everything queued behind that
     * waits 6 to 15 ms for it.
     */
    private void open(Scene.Item i, RectF at) {
      Handler h = getHandler();
      if (h != null) h.postAtFrontOfQueue(() -> launch(i, at));
    }

    private void letter(int n) {
      keys(false);
      if (Library.jump(n)) Buzz.play(Buzz.TICK);
      run();
    }

    /** Past the last page the page moves slower than the finger, so it must also be let go slower. */
    private float give() {
      float max = last() * Scene.W, seen = Scene.pageX < 0 ? -Scene.pageX : Scene.pageX - max;
      if (seen <= 0) return 1;
      float k = 1 - Math.min(.98f, seen / Scene.W);
      return .55f * k * k;
    }

    private float band(float d) { return (1 - 1 / (d * .55f / Scene.W + 1)) * Scene.W; }
  }

  void corner(float x, float y) { pad.corner(x, y); }

  /** Whatever of HyperOS lay over it has gone. */
  @Override
  public void onWindowFocusChanged(boolean has) {
    super.onWindowFocusChanged(has);
    focused = has;
    if (pad != null)
      if (has) pad.light.on();
      else pad.light.off();
    Gestures g = Gestures.self;
    if (has && g != null) g.ui.post(g::forget);
  }

  private void notifications() {
    if (Gestures.self != null) Gestures.self.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
  }
}
