package com.gathin.tvhome.m3;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;

import com.gathin.tvhome.R;
import com.gathin.tvhome.m3.M3Data.Item;
import com.gathin.tvhome.m3.M3Data.Row;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The Material 3 Expressive home: pill tabs and round tonal icon buttons, a hero with a Play / Details /
 * Trailer button group that follows focus and re-seeds the colour scheme from its artwork, landscape title
 * cards, genre tiles in expressive shapes, and app banners. Sources: Nuvio (Continue watching), Xperience
 * (For you, Movies, Shows, genres), TiviMate (Live) and YouTube.
 *
 * Try it without changing Home:  adb shell am start -n com.gathin.tvhome/.m3.M3Home
 * Connect Xperience (stored on this TV only):  ... M3Home --es xperience_url '<manifest link>'
 * Sample data for an emulator:  ... M3Home --ez m3_demo true   (catalogs pushed to files/sample/)
 */
public class M3Home extends Activity {
    /** In front (resumed): HomeKeyService's stock_home_redirect stops re-opening Home once this is true. */
    public static volatile boolean inFront;
    private static final String[] TABS = {"For you", "Movies", "Shows", "Live", "Apps"};
    private static final int APPS_TAB = 4;
    /** Hero card: its top under the top bar, its height, and the width of its artwork (right side), in units. */
    private static final int HERO_TOP = 68, HERO_H = 248, ART_W = 520, ROWS_TOP = HERO_H + 8;
    /** Full-bleed backdrop height in layout units (the screen is 960 x 540): it has faded out by here. */
    private static final int FULL_H = 368;
    private static final String PERM = "android.permission.READ_TV_LISTINGS";
    private static final long REBUILD_MS = 60 * 60 * 1000L;
    /** The Live tab says what is on: read again when Home comes back after this long. */
    private static final long LIVE_REBUILD_MS = 2 * 60 * 1000L;
    /** Genre tile shapes, in turn: cookie, clover, burst, soft square, flower, wavy circle. {lobes, depth} */
    private static final float[][] SHAPES = {{9, .07f}, {4, .13f}, {12, .055f}, {4, .05f}, {6, .1f}, {8, .045f}};

    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    /**
     * Taken off again in onDestroy(): Android keeps the window when Launcher settings rebuild Home, and the listener
     * with it, so every earlier Home stayed in memory and answered each press too.
     */
    private final android.view.ViewTreeObserver.OnGlobalFocusChangeListener focusListener = (old, now) -> onFocus(now);
    private View bg;
    /** Full-bleed mode (config m3_hero_full_bleed): the backdrop fills the screen behind everything, no card. */
    private boolean full;
    private View fullBg;
    /** Screen pixels per layout unit (2 on a 1080p TV): hero art is drawn at this scale, so it isn't stretched. */
    private static float K = 2f;
    /** Launcher settings (M3Settings) as read when this screen was built; a change rebuilds it. */
    private int settingsRev;
    /** The microphone is in the top bar; setup or the install script can change that too, so onResume looks again. */
    private boolean micShown;
    private int advanceMs = 10_000;
    private boolean fixedAccent, nowEnabled = true;
    private FrameLayout content, heroCard;
    private final GradientDrawable heroBg = new GradientDrawable();
    /** The card colour heroBg shows or is easing towards, and the easing. */
    private int heroColor;
    private android.animation.ValueAnimator heroColorAnim;
    private Dots dots;
    private boolean heroShown = true;
    private String composedUrl = "\0";
    private final ColorDrawable windowColor = new ColorDrawable(M3Style.surface);
    private volatile int bgGen;
    private M3Style.PolarShape inputsShape;
    /** The top left button: Inputs, or what Launcher settings gives it instead (topLeft, M3Data.topLeft). */
    private ImageView inputsBtn;
    private String topLeft;
    private android.widget.PopupWindow inputsMenu, appMenu;
    /** Open Home with its Inputs menu showing (RemoteKeys' "inputs", InputsRequestActivity). */
    public static final String ACTION_INPUTS = "com.gathin.tvhome.m3.INPUTS";
    private boolean inputsAsked;
    /** Move mode from the app menu: Left/Right carry this card along its row, OK or Back puts it down. */
    private Card moving;
    private List<String> moveOrder;
    private int swallowUp = -1;
    /** An uninstall dialog was opened: rebuild the app rows on return. */
    private boolean appsDirty;
    private String nuvioSeen;                         // the Nuvio in use at the last check
    private final List<TabView> tabViews = new ArrayList<>();
    private final List<IconButton> iconButtons = new ArrayList<>();
    private LinearLayout heroButtons;
    private M3Motion.SlidingBar tabBar;
    private LinearLayout heroText;
    /** The title's logo, in the title's place when it has one. */
    private android.widget.ImageView heroLogo;
    private boolean logosOn;
    /** The current title's logo once looked up (null: none), whether that is settled, and what waits for it. */
    private Bitmap logoBmp;
    private boolean logoReady = true, artWaits;
    private Runnable onLogo;
    private final Runnable logoTimeout = this::logoSettled;
    private static final int LOGO_WAIT_MS = 1200, LOGO_W = 300, LOGO_H = 82;
    private TextView weather;
    private ImageView weatherIcon;
    private TextView clock, heroTitle, heroMeta, heroDesc, heroChip;
    /** The hero's one focus stop: Left/Right turn its pages, OK plays, holding OK opens showHeroMenu(). */
    private PillButton playBtn;
    private TextView holdHint;
    private long pagedAt;
    private RecyclerView rowsRv;
    private final List<Row> rows = new ArrayList<>();
    private final RowsAdapter rowsAdapter = new RowsAdapter();
    private final RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();

    private int tab = 0, focusedRow = -1;
    /** Goes up with every page built: work for an earlier one is dropped. */
    private volatile int generation;
    private Item genre;            // non-null while a genre's rows are shown
    /** genre is this while the search page is open: its field sits in the hero card, results fill the rows. */
    private final Item SEARCH = new Item();
    private android.widget.EditText searchField;
    private LinearLayout heroMetaRow;
    private String lastQuery;
    private final Runnable searchRun = () -> runSearch(false);
    private long lastBuild = 0;
    private Item heroItem;
    /** The row the hero's title came from: Left and Right at the ends of its buttons page through it. */
    private Row heroRow;
    private String backdropUrl;
    private final Runnable heroBackdrop = this::loadBackdrop;
    /** A hero title waiting for its artwork (see setHero()), the artwork it waits for, and its time limit. */
    private Runnable heroTextPending;
    private String heroTextUrl;
    private final Runnable heroTextTimeout = () -> flushHeroText(null);
    private static final int TEXT_WAIT_MS = 3000;
    /** A new colour scheme is worked out but not yet painted: compose() paints it with its picture. */
    private boolean paletteDirty;
    private static final android.view.animation.Interpolator SCROLL_EASE = new android.view.animation.DecelerateInterpolator(2f);
    /** False while the hero shows a card picked by focus: its artwork shows, but the colours stay the hero's. */
    private boolean backdropSeeds = true, focusPick;
    private final Row continueRow = new Row("Continue watching", M3Data.CONTINUE);
    /** Nuvio's Continue watching; continueRow is Now Playing (when something plays) followed by these. */
    private List<Item> watchItems = new ArrayList<>();
    /** Now Playing: what Android's media sessions report (Spotify and others), as the hero's first page. */
    private NowPlaying nowPlaying;
    /** What the Live tab's On now page was built from, to rebuild it when that changes. */
    private String liveKey;
    private boolean nowStarted;
    private final Item nowItem = new Item();
    private String nowKey;
    private final Runnable mediaTick = new Runnable() {
        @Override public void run() {
            if (nowPlaying == null || !nowPlaying.active() || !nowPlaying.playing || !inFront) return;   // onNowPlaying() starts it again
            updateNowWave();
            main.postDelayed(this, 1000);
        }
    };

    /** The hero's wave follows the track's position while Now Playing is shown. */
    private void updateNowWave() {
        if (heroItem != nowItem || nowPlaying == null || !nowPlaying.active()) return;
        float p = nowPlaying.progress();
        nowItem.progress = p;
        heroWave.progress = Math.max(0, p);
        heroWave.setVisibility(p > 0 ? View.VISIBLE : View.GONE);
        heroWave.invalidate();
    }
    private int heroPage;
    private WaveProgress heroWave;
    /** Title cards drawn with their logo, by artwork, logo and size. */
    private final android.util.LruCache<String, Bitmap> titleArt = new android.util.LruCache<String, Bitmap>(10 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getAllocationByteCount(); }
    };
    /** Continue watching turns its page every 10 s while nobody is on its buttons. */
    private final Runnable heroAdvance = new Runnable() {
        @Override public void run() {
            View f = getCurrentFocus();
            boolean menuOpen = inputsMenu != null && inputsMenu.isShowing() || appMenu != null && appMenu.isShowing();
            if (pinnedHero() && heroShown && !menuOpen && continueRow.items.size() > 1
                    && heroItem != nowItem && (f == null || f.getParent() != heroButtons)) pageHero(1);
            else { main.removeCallbacks(this); if (advanceMs > 0) main.postDelayed(this, advanceMs); }
        }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
            // The weather by it, at most once an hour and only while Home is on screen.
            if (M3Weather.due(M3Home.this)) M3Work.run(M3Work.DATA, () -> {
                M3Weather.refresh(getApplicationContext());
                main.post(M3Home.this::paintWeather);
            });
            paintWeather();
            // A newer M3 Home, looked for once a day: only a dot on the gear.
            if (M3Update.due(M3Home.this)) M3Work.run(M3Work.DATA, () -> {
                M3Update.look(getApplicationContext());
                main.post(M3Home.this::paintUpdate);
            });
            paintUpdate();
            main.postDelayed(this, 30_000);
        }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        M3Style.init(this);
        readSettings();
        M3Images.init(this);
        buildUi();
        takeExtras(getIntent());
        inputsAsked = savedInstanceState == null && ACTION_INPUTS.equals(getIntent().getAction());
        if (checkSelfPermission(PERM) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{PERM}, 1);
        selectTab(0, true);
    }

    /** Launcher settings that shape the screen: read once per build of it. */
    private void readSettings() {
        settingsRev = M3Data.settingsRev(this);
        M3Style.pureBlack = M3Data.opt(this, "pure_black", false);
        int accent = M3Data.optInt(this, "accent", -1);
        fixedAccent = accent >= 0;
        M3Style.seed(fixedAccent ? accent : M3Style.seedHue);
        windowColor.setColor(M3Style.surface);
        advanceMs = M3Data.optInt(this, "hero_advance", 10) * 1000;
        nowEnabled = M3Data.opt(this, "now_playing", true);
        logosOn = M3Data.opt(this, "hero_logos", true);
        // Sharp: the hero art at screen pixels. Balanced: three quarters of that, quicker page turns.
        K = M3Style.u(960) / 960f * (M3Data.opt(this, "hero_sharp", true) ? 1f : .75f);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (ACTION_INPUTS.equals(intent.getAction())) { inputsAsked = true; return; }   // onResume opens the menu
        if (takeExtras(intent)) { selectTab(tab, true); return; }
        // Home pressed while on Home: back to the top of For you.
        if (tab != 0 || genre != null) selectTab(0, true); else scrollTop();
    }

    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] p, @NonNull int[] r) {
        if (code == ASK_BLUETOOTH) bluetoothAnswered(r);
        else selectTab(tab, true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        inFront = true;
        if (M3Data.settingsRev(this) != settingsRev || M3Assistant.showMic(this) != micShown) { recreate(); return; }   // back from Launcher settings
        // The general edition's first run: the setup wizard, once.
        if (getResources().getBoolean(R.bool.m3_setup_wizard) && !M3Data.setupDone(this)) {
            startActivity(new Intent(this, M3Setup.class));
        }
        if (inputsAsked) { inputsAsked = false; main.postDelayed(() -> { if (inFront) showInputs(); }, 200); }
        // Put the remote's button helper back if a force stop took it off (restore_key_services).
        M3Work.run(M3Work.DATA, () -> com.gathin.tvhome.InputNamesBridge.restoreKeyServices(this));
        main.post(tick);
        main.removeCallbacks(heroAdvance);
        if (advanceMs > 0) main.postDelayed(heroAdvance, advanceMs);
        startNowPlaying();
        main.removeCallbacks(mediaTick);
        main.post(mediaTick);
        // A Nuvio installed or removed meanwhile: the titles on screen would open the wrong one.
        M3Work.run(M3Work.DATA, () -> {
            String nuvio = String.valueOf(M3Data.nuvio(this));
            main.post(() -> {
                boolean changed = nuvioSeen != null && !nuvio.equals(nuvioSeen);
                nuvioSeen = nuvio;
                if (changed && inFront) selectTab(tab, true);
            });
        });
        if (appsDirty || System.currentTimeMillis() - lastBuild > (tab == 3 && genre == null ? LIVE_REBUILD_MS : REBUILD_MS)) { appsDirty = false; selectTab(tab, true); }
        else refreshContinueWatching();
        // Coming back with the tabs focused: make sure no row is left part-scrolled over the hero.
        main.postDelayed(() -> {
            if (getCurrentFocus() instanceof TabView && rowsRv.computeVerticalScrollOffset() != 0) snapTo(0);
        }, 400);
    }

    @Override
    protected void onPause() {
        super.onPause();
        inFront = false;
        main.removeCallbacks(tick);
        main.removeCallbacks(heroAdvance);
        main.removeCallbacks(mediaTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (nowPlaying != null) nowPlaying.stop();
        // Whatever is still on its way finds nobody here, and nothing keeps this screen in memory.
        root.getViewTreeObserver().removeOnGlobalFocusChangeListener(focusListener);
        generation++;
        bgGen++;
        main.removeCallbacksAndMessages(null);
        if (heroColorAnim != null) heroColorAnim.cancel();
        rowsRv.setAdapter(null);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Leave the memory to the app being opened: decoded pictures come back from the disk cache.
        M3Images.trim();
        M3Images.flush();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        M3Images.trim();
        if (level >= TRIM_MEMORY_BACKGROUND) titleArt.evictAll();    // the cards on screen keep theirs
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_UP && k == swallowUp) { swallowUp = -1; return true; }
        // The remote's Settings button, when the button helper (HomeKeyService) isn't on to take it first.
        if (moving == null && com.gathin.tvhome.InputNamesBridge.isSettingsKey(this, k)) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) showSettingsMenu();
            return true;
        }
        if (moving == null) return super.dispatchKeyEvent(e);
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE)
            return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                moveBy(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            } else if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                moveRow(k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
            } else if (e.getRepeatCount() == 0 && (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                    || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE)) {
                swallowUp = k;                        // or its key-up would open the app (or walk up to the tabs)
                endMove();
            }
        }
        return true;                                  // the rest waits until the app is put down
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // The hero is one focus stop, so Left and Right always turn its page (steadily while held). On For you that
        // is Continue watching; on the other tabs the row its title came from. Never on to the tabs above.
        if (playBtn.isFocused() && (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.getRepeatCount() == 0 || event.getEventTime() - pagedAt > 450) {
                pagedAt = event.getEventTime();
                pageHero(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            }
            return true;
        }
        // Up from the hero goes to the tab you are on (by geometry it would be the Inputs button, right above).
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && playBtn.isFocused() && tabViews.get(tab).requestFocus()) return true;
        // Up from the first row goes to the hero's button (by geometry it could reach the search button first).
        View f = getCurrentFocus();
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && f instanceof Card && rows.indexOf(((Card) f).row) == 0
                && heroButtons.getVisibility() == View.VISIBLE && playBtn.requestFocus()) return true;
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            // Home never closes. Back leaves a genre, then walks up to the tabs.
            if (genre != null) {
                selectTab(tab, true);
                scrollTop();
            } else if (!(getCurrentFocus() instanceof TabView)) {
                scrollTop();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** --es xperience_url (stored, then dropped from the intent) and --ez m3_demo. True if anything changed. */
    private boolean takeExtras(Intent i) {
        // The general edition takes no extras: any app on the TV can start Home, and could swap the add-on link.
        if (i == null || getResources().getBoolean(R.bool.m3_setup_wizard)) return false;
        // Here they come from the install script, over ADB: with debugging off, it's another app asking.
        if (Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 0
                && Settings.Global.getInt(getContentResolver(), "adb_wifi_enabled", 0) == 0) return false;
        boolean changed = false;
        if (i.hasExtra("m3_demo")) {
            M3Data.setDemo(this, i.getBooleanExtra("m3_demo", false));
            i.removeExtra("m3_demo");
            changed = true;
        }
        String url = i.getStringExtra("xperience_url");
        if (url != null) {
            boolean ok = M3Data.setXperience(this, url.trim());
            i.removeExtra("xperience_url");
            Toast.makeText(this, ok ? "Xperience connected" : "That doesn't look like an add-on manifest link", Toast.LENGTH_LONG).show();
            changed |= ok;
        }
        return changed;
    }

    // ------------------------------------------------------------------ layout

    private void buildUi() {
        root = new FrameLayout(this);
        root.setClipChildren(false);
        setContentView(root);

        // The screen is the window's plain surface colour. Only the hero's artwork is a picture, with its scrim
        // and rounded corners baked in (see bake()): painting large pictures was most of a frame's GPU time.
        getWindow().setBackgroundDrawable(windowColor);
        full = M3Data.opt(this, "hero_full", getResources().getBoolean(R.bool.m3_hero_full_bleed));
        if (full) {                                   // behind the top bar and the rows; fades out past the apps row
            fullBg = new View(this);
            // Only the top FULL_H of the screen: below it the backdrop is the plain window colour anyway, and a
            // smaller picture is what keeps the page-turn cross-fade (two pictures blended) inside a frame.
            root.addView(fullBg, new FrameLayout.LayoutParams(-1, u(FULL_H)));
        }

        // Everything under the top bar: the hero card, and the rows, which slide up into its place once you move
        // past the first row. Clipped at the top so the hero slides out under the top bar, not over it.
        content = new FrameLayout(this);
        FrameLayout.LayoutParams cop = new FrameLayout.LayoutParams(-1, -1);
        cop.topMargin = u(HERO_TOP);
        root.addView(content, cop);
        // A plain rect clip: cheap. It starts just above the area, still below the tabs, so the ring round an app
        // being moved in a row without a title isn't cut off.
        content.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRect(0, -u(8), v.getWidth(), v.getHeight());
            }
        });
        content.setClipToOutline(true);
        content.setClipChildren(false);               // focus rings at the hero's edge; the outline still clips the top
        heroCard = new FrameLayout(this);
        heroCard.setClipChildren(false);
        heroBg.setCornerRadius(u(28));
        if (!full) heroCard.setBackground(heroBg);
        FrameLayout.LayoutParams hcp = new FrameLayout.LayoutParams(-1, u(HERO_H));
        hcp.setMargins(u(48), 0, u(48), 0);
        content.addView(heroCard, hcp);
        bg = new View(this);
        heroCard.addView(bg, new FrameLayout.LayoutParams(u(ART_W), -1, Gravity.END));
        if (full) bg.setVisibility(View.GONE);
        dots = new Dots(this);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(u(90), u(7), Gravity.END | Gravity.BOTTOM);
        dlp.setMargins(0, 0, u(26), u(full ? 20 : 32));   // level with the button
        heroCard.addView(dots, dlp);

        // Top bar: Inputs, tabs in a pill, search, then the clock, mic and settings.
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setClipChildren(false);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, u(40));
        tp.setMargins(u(44), u(16), u(44), 0);
        root.addView(top, tp);

        // Top left: the expressive cookie shape, opening a menu of the TV's HDMI inputs (the PS5 and so on), or on a
        // stick or box, which has none, quick actions. Launcher settings can make it an app, or hide it.
        topLeft = M3Data.topLeft(this);
        inputsShape = new M3Style.PolarShape(M3Style.tertiary, 9, .07f);
        inputsBtn = new ImageView(this);
        inputsBtn.setBackground(inputsShape);
        inputsBtn.setImageResource(topLeft.equals(M3Data.TL_QUICK) ? R.drawable.m3_ic_quick : R.drawable.m3_ic_input);
        inputsBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        inputsBtn.setPadding(u(11), u(11), u(11), u(11));
        String topLeftApp = topLeft.startsWith(M3Data.TL_APP) ? topLeft.substring(M3Data.TL_APP.length()) : null;
        if (topLeftApp != null) {
            inputsBtn.setImageDrawable(M3Data.appIcon(this, topLeftApp, .5f));
            inputsBtn.setPadding(u(7), u(7), u(7), u(7));
        }
        inputsBtn.setFocusable(true);
        inputsBtn.setContentDescription(M3Data.topLeftName(this, topLeft));
        inputsBtn.setOnFocusChangeListener((v, has) -> {
            M3Style.springScale(v, has ? 1.15f : 1f);
            inputsBtn.animate().rotation(has ? 360f / 9 / 2 : 0).setDuration(380)
                    .setInterpolator(new OvershootInterpolator(2.2f)).start();
            paintInputs();
        });
        inputsBtn.setOnClickListener(v -> {
            if (topLeftApp != null) {
                Intent i = M3Data.launchIntent(this, topLeftApp);
                if (i != null) launch(i); else Toast.makeText(this, "That app isn't installed", Toast.LENGTH_SHORT).show();
            } else if (topLeft.equals(M3Data.TL_QUICK)) showQuickActions();
            else showInputs();
        });
        inputsBtn.setOnLongClickListener(v -> {
            launch(new Intent(this, M3Settings.class).putExtra(M3Settings.EXTRA_TOP_LEFT, true));
            return true;
        });
        boolean corner = !topLeft.equals(M3Data.TL_NONE);
        if (!corner) inputsBtn.setVisibility(View.GONE);
        top.addView(inputsBtn, new LinearLayout.LayoutParams(u(40), u(40)));

        // Coming up from the content, focus lands on the current tab, never a neighbour (that would switch tabs).
        tabBar = new M3Motion.SlidingBar(this) {
            @Override void moved(View t) { ((TabView) t).tint(); }
            @Override public void addFocusables(java.util.ArrayList<View> views, int direction, int mode) {
                View f = getCurrentFocus();
                boolean fromOutside = f == null || !(f instanceof TabView);
                if (fromOutside && direction == View.FOCUS_UP && tab < tabViews.size()) views.add(tabViews.get(tab));
                else super.addFocusables(views, direction, mode);
            }
        };
        tabBar.setPadding(u(4), u(4), u(4), u(4));
        tabBar.setClipChildren(false);
        tabBar.setClipToPadding(false);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-2, -1);
        barLp.leftMargin = corner ? u(12) : 0;
        top.addView(tabBar, barLp);
        for (int i = 0; i < TABS.length; i++) {
            TabView t = new TabView(this, i);
            tabViews.add(t);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
            if (i > 0) lp.leftMargin = u(2);
            tabBar.addView(t, lp);
        }
        // Search sits by the tabs, as in the mockup; mic and settings by the clock.
        addTopButton(top, R.drawable.m3_ic_search, this::openSearch);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        clock = text(18, M3Style.flex(650, 75));
        clock.setLetterSpacing(.02f);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.rightMargin = u(6);
        addWeather(top);
        top.addView(clock, cp);
        micShown = M3Assistant.showMic(this);         // Launcher settings > Google Assistant
        if (micShown) addTopButton(top, R.drawable.m3_ic_mic, () -> assist(false)).setContentDescription("Google Assistant");
        addTopButton(top, R.drawable.m3_ic_settings, this::showSettingsMenu);
        // The top bar's ends are walls, like a row's: Right from settings and Left from Inputs stay put.
        View gear = iconButtons.get(iconButtons.size() - 1);
        gear.setId(View.generateViewId());
        gear.setNextFocusRightId(gear.getId());
        inputsBtn.setId(View.generateViewId());
        inputsBtn.setNextFocusLeftId(inputsBtn.getId());
        if (!corner) {                                // the first tab is the end then
            tabViews.get(0).setId(View.generateViewId());
            tabViews.get(0).setNextFocusLeftId(tabViews.get(0).getId());
        }
        // Long-press settings: M3 Home's own setup (Nuvio, Live TV apps, Xperience, the Home button) again.
        iconButtons.get(iconButtons.size() - 1).setOnLongClickListener(v -> {
            startActivity(new Intent(this, M3Setup.class));
            return true;
        });

        // Hero text, inside the card on the left: follows focus.
        LinearLayout hero = new LinearLayout(this);
        heroText = hero;
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setClipChildren(false);
        hero.setClipToPadding(false);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(u(430), -1);
        // Full bleed: text lines up with the rows. The card: even space above the chip and below the button.
        if (full) hp.setMargins(0, u(22), 0, 0); else hp.setMargins(u(34), u(20), 0, u(20));
        heroCard.addView(hero, hp);
        heroChip = text(9, M3Style.flex(650, 100));
        heroChip.setPadding(u(9), u(4), u(9), u(4));
        heroChip.setLetterSpacing(.03f);
        hero.addView(heroChip, new LinearLayout.LayoutParams(-2, -2));
        // Display type: Roboto Flex, heavy and wide, up to two lines; long titles shrink to fit.
        heroTitle = text(46, M3Style.flex(900, 130));
        heroTitle.setMaxLines(2);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setGravity(Gravity.BOTTOM | Gravity.START);
        heroTitle.setLetterSpacing(-.025f);
        heroTitle.setLineSpacing(0, .9f);
        heroTitle.setAutoSizeTextTypeUniformWithConfiguration(u(26), u(46), 1, TypedValue.COMPLEX_UNIT_PX);
        // In the card the title takes the room the lines below it leave, and sits at its bottom: the button stays put at
        // the card's lower edge and the title, its details and the button always read as one block.
        LinearLayout.LayoutParams htp = full ? new LinearLayout.LayoutParams(-1, u(88))
                : new LinearLayout.LayoutParams(-1, 0, 1);
        htp.topMargin = u(2);
        FrameLayout titleBox = new FrameLayout(this);
        titleBox.setClipChildren(false);
        hero.addView(titleBox, htp);
        titleBox.addView(heroTitle, new FrameLayout.LayoutParams(-1, -1));
        heroLogo = new android.widget.ImageView(this);
        heroLogo.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);   // sized to the logo's own shape
        heroLogo.setVisibility(View.GONE);
        titleBox.addView(heroLogo, new FrameLayout.LayoutParams(0, 0, Gravity.BOTTOM | Gravity.START));
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        // Fixed heights here and for the description: the button below never moves with the length of the text.
        LinearLayout.LayoutParams hmp = new LinearLayout.LayoutParams(-2, u(15));
        hmp.topMargin = u(8);
        hero.addView(metaRow, hmp);
        heroMetaRow = metaRow;
        heroMeta = text(11, M3Style.flex(600, 100));
        heroMeta.setMaxLines(1);
        heroMeta.setEllipsize(TextUtils.TruncateAt.END);
        metaRow.addView(heroMeta);
        heroWave = new WaveProgress(this);          // how far into a Continue watching title
        LinearLayout.LayoutParams wvp = new LinearLayout.LayoutParams(u(130), u(8));
        wvp.leftMargin = u(12);
        metaRow.addView(heroWave, wvp);
        heroDesc = text(10.5f, M3Style.flex(420, 100));
        heroDesc.setMaxLines(2);
        heroDesc.setEllipsize(TextUtils.TruncateAt.END);
        heroDesc.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams hdp = new LinearLayout.LayoutParams(u(360), full ? u(32) : -2);
        hdp.topMargin = u(6);
        hero.addView(heroDesc, hdp);
        buildSearchField(hero);

        // A filled Play, and a hint at what holding OK offers.
        heroButtons = new LinearLayout(this);
        heroButtons.setGravity(Gravity.CENTER_VERTICAL);
        heroButtons.setClipChildren(false);
        LinearLayout.LayoutParams hbp = new LinearLayout.LayoutParams(-2, u(36));
        hbp.topMargin = u(full ? 14 : 12);
        hero.addView(heroButtons, hbp);
        playBtn = new PillButton(this, R.drawable.m3_ic_play, true);
        heroButtons.addView(playBtn, new LinearLayout.LayoutParams(-2, -1));
        holdHint = text(10, M3Style.flex(520, 100));
        holdHint.setText("Hold OK for more");
        LinearLayout.LayoutParams hhp = new LinearLayout.LayoutParams(-2, -2);
        hhp.leftMargin = u(16);
        heroButtons.addView(holdHint, hhp);
        playBtn.setOnClickListener(v -> {
            if (heroItem == nowItem) { mediaControl(0); return; }
            if (heroItem == null) return;
            if (heroItem.play == null && heroItem.action == null && heroItem.details != null) launch(heroItem.details);
            else open(heroItem, heroItem.play);
        });
        playBtn.setOnLongClickListener(v -> showHeroMenu());
        heroButtons.setVisibility(View.INVISIBLE);

        // Rows.
        rowsRv = new RecyclerView(this);
        // Rows are lined up under the hero by snapTo() alone: the list's own scroll-to-focused-card would run on
        // top of it and leave the row too high.
        rowsRv.setLayoutManager(new LinearLayoutManager(this) {
            // Keeps the row above (scrolled off the top) and the next one laid out, so Up/Down can land on the same
            // column and a quick run of presses never waits for a row to be built.
            @Override protected void calculateExtraLayoutSpace(@NonNull RecyclerView.State state, @NonNull int[] extra) {
                extra[0] = u(320);
                extra[1] = u(320);
            }
            @Override public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                    @NonNull android.graphics.Rect rect, boolean immediate, boolean focusedChildVisible) {
                return false;
            }
        });
        rowsRv.setItemAnimator(null);
        rowsRv.setClipChildren(false);
        rowsRv.setClipToPadding(false);
        rowsRv.setPadding(0, 0, 0, u(220));
        rowsRv.setAdapter(rowsAdapter);
        // Laid out under the hero (so focus moves between them the right way) and as tall as the whole content
        // area, so that sliding it up into the hero's place fills the screen.
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(-1, u(540 - HERO_TOP));
        rp.topMargin = u(ROWS_TOP);
        content.addView(rowsRv, rp);

        root.getViewTreeObserver().addOnGlobalFocusChangeListener(focusListener);
        applyPalette();
        compose(null);
    }

    /** The weather next to the clock, when it's on in Launcher settings: a sign and the temperature. */
    private void addWeather(LinearLayout top) {
        weatherIcon = new ImageView(this);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(u(20), u(20));
        ip.rightMargin = u(5);
        top.addView(weatherIcon, ip);
        weather = text(18, M3Style.flex(650, 75));
        weather.setLetterSpacing(.02f);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.rightMargin = u(14);
        top.addView(weather, wp);
        paintWeather();
    }

    private void paintUpdate() {
        IconButton gear = iconButtons.get(iconButtons.size() - 1);
        boolean there = M3Update.available(this) != null;
        gear.setBadge(there);
        gear.setContentDescription(there ? "Settings, update available" : "Settings");
    }

    private void paintWeather() {
        String now = M3Weather.label(this);
        weather.setVisibility(now == null ? View.GONE : View.VISIBLE);
        weatherIcon.setVisibility(now == null ? View.GONE : View.VISIBLE);
        if (now == null) return;
        weather.setText(now);
        weather.setTextColor(M3Style.onSurface);
        weatherIcon.setImageResource(M3Weather.icon(this));
        weatherIcon.setImageTintList(ColorStateList.valueOf(M3Style.primary));
    }

    private View addTopButton(LinearLayout top, int icon, Runnable action) {
        IconButton b = new IconButton(this, icon);
        b.setOnClickListener(v -> action.run());
        iconButtons.add(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(40), u(40));
        lp.leftMargin = u(8);
        top.addView(b, lp);
        return b;
    }

    private void paintInputs() {
        boolean f = inputsBtn.isFocused();
        inputsShape.setColor(f ? M3Style.primary : M3Style.tertiary);
        inputsBtn.setImageTintList(topLeft.startsWith(M3Data.TL_APP) ? null       // an app keeps its own colours
                : ColorStateList.valueOf(f ? M3Style.onPrimary : M3Style.surface));
    }

    // ------------------------------------------------------------------ app menu

    /** On For you itself, whose apps row has its own list and order (not a genre's page or search). */
    private boolean onForYou() { return tab == 0 && genre == null; }

    /** The list of every app with a switch: what For you's row shows. */
    private void chooseApps() {
        launch(new Intent(this, M3Settings.class).putExtra(M3Settings.EXTRA_HOME_APPS, true));
    }

    private void addToForYou(Item it) {
        List<String> l = M3Data.homeApps(this);
        if (!l.contains(it.subtitle)) l.add(it.subtitle);
        M3Data.setHomeApps(this, l);
        Toast.makeText(this, it.title + " is now on For you", Toast.LENGTH_SHORT).show();
    }

    private void removeFromForYou(Card card) {
        Item it = card.item;
        Row r = card.row;
        List<String> l = M3Data.homeApps(this);
        l.remove(it.subtitle);
        M3Data.setHomeApps(this, l);
        Toast.makeText(this, it.title + " is off For you. It's still in Apps.", Toast.LENGTH_SHORT).show();
        if (!onForYou() || !(card.getParent() instanceof RecyclerView)) return;
        RecyclerView rv = (RecyclerView) card.getParent();
        // After the menu has closed: the next card takes the focus before this one goes, or it lands elsewhere.
        main.postDelayed(() -> {
            int i = r.items.indexOf(it);
            if (i < 0 || rows.indexOf(r) < 0 || rv.getAdapter() == null) return;
            RecyclerView.ViewHolder next = rv.findViewHolderForAdapterPosition(i + 1);
            if (next != null) next.itemView.requestFocus();
            r.items.remove(i);
            rv.getAdapter().notifyItemRemoved(i);
        }, 120);
    }

    /** Long press on an app: Move, on or off For you, Uninstall, Force stop, App info. */
    private void showAppMenu(Card card) {
        Item it = card.item;
        String pkg = it.subtitle;
        PackageManager pm = getPackageManager();
        boolean builtIn = false;
        try {
            android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            builtIn = (ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        LinearLayout list = menuList(it.title);
        addMenuRow(list, R.drawable.m3_ic_move, "Move", null, () -> startMove(card));
        if (M3Data.homeApps(this).contains(pkg)) addMenuRow(list, R.drawable.m3_ic_remove, "Remove from For you", null, () -> removeFromForYou(card));
        else addMenuRow(list, R.drawable.m3_ic_add, "Add to For you", null, () -> addToForYou(it));
        if (onForYou()) addMenuRow(list, R.drawable.m3_ic_apps, "Choose apps", null, this::chooseApps);
        boolean fixed = builtIn;
        addMenuRow(list, R.drawable.m3_ic_delete, "Uninstall", fixed ? "Built in" : null, () -> {
            if (fixed) {
                Toast.makeText(this, it.title + " is built into the TV. App info can disable it.", Toast.LENGTH_LONG).show();
                return;
            }
            appsDirty = true;
            launch(new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + pkg)));
        });
        addMenuRow(list, R.drawable.m3_ic_stop, "Force stop", null, () -> forceStop(it));
        addMenuRow(list, R.drawable.m3_ic_info, "App info", null, () -> launch(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + pkg))));
        popMenu(list, card);
    }

    private LinearLayout menuList(String title) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(u(8), u(10), u(8), u(8));
        list.setClipToPadding(false);
        list.setBackground(M3Style.round(M3Style.surfaceHigh, 22));
        TextView head = text(10, M3Style.flex(650, 100));
        head.setText(title);
        head.setMaxLines(1);
        head.setEllipsize(TextUtils.TruncateAt.END);
        head.setTextColor(M3Style.onSurfaceVar);
        head.setPadding(u(12), 0, u(12), u(8));
        list.addView(head);
        return list;
    }

    /** Opens a menuList() by the view it is about. */
    private void popMenu(LinearLayout list, View anchor) {
        appMenu = new android.widget.PopupWindow(list, u(200), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        appMenu.setElevation(u(12));
        appMenu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // Below the view when it fits, else above it (a drop-down near the bottom ran off the screen).
        list.measure(View.MeasureSpec.makeMeasureSpec(u(200), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int[] at = new int[2];
        anchor.getLocationInWindow(at);
        int h = list.getMeasuredHeight(), gap = u(10), screen = root.getHeight();
        int y = at[1] + anchor.getHeight() + gap + h <= screen - u(12) ? at[1] + anchor.getHeight() + gap : at[1] - gap - h;
        int x = Math.max(u(12), Math.min(at[0], root.getWidth() - u(200) - u(12)));   // on screen at the right edge
        appMenu.showAtLocation(root, Gravity.TOP | Gravity.START, x, Math.max(u(12), y));
        list.getChildAt(1).requestFocus();
    }

    /** Quick actions, the top left button's menu where there are no inputs: only what works on this device. */
    private void showQuickActions() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(u(8), u(10), u(8), u(8));
        list.setClipToPadding(false);
        list.setBackground(M3Style.round(M3Style.surfaceHigh, 22));
        TextView head = text(10, M3Style.flex(650, 100));
        head.setText("Quick actions");
        head.setTextColor(M3Style.onSurfaceVar);
        head.setPadding(u(12), 0, 0, u(8));
        list.addView(head);
        if (com.gathin.tvhome.InputNamesBridge.canSleep()) addMenuRow(list, R.drawable.m3_ic_sleep, "Sleep", null,
                () -> com.gathin.tvhome.InputNamesBridge.action(this, "sleep"));
        addMenuRow(list, R.drawable.m3_ic_picture, "Screensaver", null,
                () -> com.gathin.tvhome.InputNamesBridge.action(this, "screensaver"));
        Intent bluetooth = bluetoothPage(this);
        if (bluetooth != null) addMenuRow(list, R.drawable.m3_ic_bluetooth, "Bluetooth", null,
                () -> openBluetooth(bluetooth));
        addMenuRow(list, R.drawable.m3_ic_wifi, "Wi-Fi", null,
                () -> com.gathin.tvhome.InputNamesBridge.action(this, "wifi"));
        appMenu = new android.widget.PopupWindow(list, u(220), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        appMenu.setElevation(u(12));
        appMenu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        appMenu.showAsDropDown(inputsBtn, 0, u(8));
        list.getChildAt(1).requestFocus();
    }

    /** The TV's Bluetooth page, or Android TV's "pair a remote or accessory"; null where neither opens. */
    static Intent bluetoothPage(android.content.Context c) {
        for (String action : new String[]{Settings.ACTION_BLUETOOTH_SETTINGS, "com.google.android.intent.action.CONNECT_INPUT"}) {
            Intent i = new Intent(action);
            android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (r == null || !r.activityInfo.exported || r.activityInfo.name.contains("Dummy")) continue;
            String need = r.activityInfo.permission;
            if (need == null || need.equals(BLUETOOTH_CONNECT) || c.checkSelfPermission(need) == PackageManager.PERMISSION_GRANTED)
                return i.putExtra(NEEDS, need);
        }
        return null;
    }

    static final String BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT", NEEDS = "m3_needs";
    private static final int ASK_BLUETOOTH = 31;

    /** Google TV opens its pairing page only for apps with Bluetooth access, and refuses the rest without an error:
     *  ask for it the first time. */
    private void openBluetooth(Intent page) {
        String need = page.getStringExtra(NEEDS);
        page.removeExtra(NEEDS);
        if (need == null || checkSelfPermission(need) == PackageManager.PERMISSION_GRANTED) launch(page);
        else requestPermissions(new String[]{need}, ASK_BLUETOOTH);
    }

    /** After the answer: the pairing page, or the TV's Settings, which leads there too. */
    private void bluetoothAnswered(int[] results) {
        Intent page = bluetoothPage(this);
        if (page == null || results.length == 0) return;                 // no answer: the question was dismissed
        page.removeExtra(NEEDS);
        launch(results[0] == PackageManager.PERMISSION_GRANTED ? page
                : com.gathin.tvhome.InputNamesBridge.systemSettings(this));
    }

    /** The gear: quick settings, the same panel the remote's Settings button opens, or a drop-down when that is off. */
    private void showSettingsMenu() {
        if (PanelButtons.on(this)) { launch(new Intent(this, M3Panel.class)); return; }
        View gear = iconButtons.get(iconButtons.size() - 1);
        LinearLayout list = M3SettingsMenu.list(this, i -> { if (appMenu != null) appMenu.dismiss(); launch(i); });
        int w = u(M3SettingsMenu.WIDTH);
        appMenu = new android.widget.PopupWindow(list, w, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        appMenu.setElevation(u(12));
        appMenu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        appMenu.showAsDropDown(gear, gear.getWidth() - w, u(8));     // right-aligned under the gear
        list.getChildAt(1).requestFocus();
    }

    private void addMenuRow(LinearLayout list, int icon, String label, String note, Runnable action) {
        M3SettingsMenu.addRow(this, list, icon, label, note, () -> {
            if (appMenu != null) appMenu.dismiss();
            action.run();
        });
    }

    /**
     * Android keeps a true force stop for system apps; a launcher may only end an app's background processes,
     * which closes it unless it's still doing something you'd notice, such as playing music.
     */
    private void forceStop(Item it) {
        String pkg = it.subtitle;
        if (nowPlaying != null && nowPlaying.active() && nowPlaying.playing && pkg.equals(nowPlaying.pkg)) {
            Toast.makeText(this, it.title + " is playing, so Android keeps it running. Pause it first, or use App info.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        am.killBackgroundProcesses(pkg);
        Toast.makeText(this, "Closed " + it.title, Toast.LENGTH_SHORT).show();
    }

    private void startMove(Card card) {
        moveOrder = onForYou() ? M3Data.homeApps(this) : M3Data.appPackages(this);
        moving = card;
        // After the menu has closed and the window has its focus back, or focus lands elsewhere (the hero).
        main.postDelayed(() -> { if (moving != null) hold(moving); }, 120);
        int at = rows.indexOf(card.row);
        boolean grid = appRow(at - 1) != null || appRow(at + 1) != null;
        Toast.makeText(this, grid ? "Move with ◀ ▶ ▲ ▼, then press OK" : "Move with ◀ ▶, then press OK",
                Toast.LENGTH_SHORT).show();
    }

    private void moveBy(int d) {
        Card c = moving;
        Row r = c.row;
        Item it = c.item;
        if (r == null || r.items == null) return;
        int i = r.items.indexOf(it), j = i + d;
        if (i < 0 || j < 0 || j >= r.items.size() || r.items.get(j).action != null) return;
        Item other = r.items.get(j);
        java.util.Collections.swap(r.items, i, j);
        swapOrder(c.item, other);
        RecyclerView rv = (RecyclerView) c.getParent();
        if (rv == null || rv.getAdapter() == null) return;
        rv.getAdapter().notifyItemMoved(i, j);
        rv.scrollToPosition(j);
        rv.post(() -> {                               // the row may have re-used views: follow the app, not the view
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(j);
            if (moving != null && vh != null && vh.itemView instanceof Card && ((Card) vh.itemView).item == it) {
                if (vh.itemView != moving) release(moving, false);
                hold((Card) vh.itemView);
            }
        });
    }

    private void swapOrder(Item x, Item y) {
        int a = moveOrder.indexOf(x.subtitle), b = moveOrder.indexOf(y.subtitle);
        if (a >= 0 && b >= 0) java.util.Collections.swap(moveOrder, a, b);
    }

    /** Row i if it holds apps (the Apps tab's grid is several rows), else null. */
    private Row appRow(int i) {
        Row r = i < 0 || i >= rows.size() ? null : rows.get(i);
        return r != null && M3Data.isApp(r.kind) && r.items != null && !r.items.isEmpty() ? r : null;
    }

    /**
     * Up/Down on the Apps tab: the app trades places with the one above or below, so nothing else shifts. A shorter
     * last row takes it at its end. The two cards stay where they are and show each other's app.
     */
    private void moveRow(int d) {
        Card from = moving;
        int at = rows.indexOf(from.row);
        Row to = at < 0 ? null : appRow(at + d);
        if (to == null) return;
        int i = from.row.items.indexOf(from.item), j = Math.min(i, to.items.size() - 1);
        if (i < 0 || to.items.get(j).action != null) return;
        RecyclerView.ViewHolder rowHolder = rowsRv.findViewHolderForAdapterPosition(at + d);
        if (!(rowHolder instanceof RowsAdapter.Holder)) return;       // still being laid out: the next press gets it
        RecyclerView.ViewHolder vh = ((RowsAdapter.Holder) rowHolder).cards.findViewHolderForAdapterPosition(j);
        if (vh == null || !(vh.itemView instanceof Card)) return;
        Card target = (Card) vh.itemView;
        Item mine = from.item, other = to.items.get(j);
        from.row.items.set(i, other);
        to.items.set(j, mine);
        swapOrder(mine, other);
        from.bind(other, from.row);
        target.bind(mine, to);
        hold(target);                                 // takes the focus, which also scrolls its row into place
        release(from, false);
    }

    /** The card being moved: focused, lifted, with a tertiary ring. */
    private void hold(Card c) {
        moving = c;
        c.requestFocus();
        c.ring.set(true, M3Style.tertiary, u(4));
        M3Style.springScale(c, c.focusScale());
    }

    private void release(Card c, boolean focused) {
        c.paint(focused);
        M3Style.springScale(c, focused ? c.focusScale() : 1f);
    }

    private void endMove() {
        Card c = moving;
        moving = null;
        if (onForYou()) {
            M3Data.setHomeApps(this, moveOrder);
        } else {
            M3Data.setHomeApps(this, M3Data.homeApps(this));   // For you keeps its row: only the Apps tab was arranged
            M3Data.setAppOrder(this, moveOrder);
        }
        release(c, c.isFocused());
    }

    /**
     * A menu under the Inputs button: the TV's HDMI inputs, named as in its Settings (a CEC device by its own
     * name, "PlayStation 5 · HDMI 2"), with whether something is on. Inputs hidden in Settings stay out.
     */
    private void showInputs() {
        android.media.tv.TvInputManager tim = (android.media.tv.TvInputManager) getSystemService(TV_INPUT_SERVICE);
        List<android.media.tv.TvInputInfo> all = new ArrayList<>();
        if (tim != null) {
            try { all.addAll(tim.getTvInputList()); } catch (RuntimeException ignored) { }
        }
        all.sort((a, b) -> String.valueOf(a.loadLabel(this)).compareToIgnoreCase(String.valueOf(b.loadLabel(this))));

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(u(8), u(10), u(8), u(8));
        list.setClipToPadding(false);              // a focused row grows 4% into the padding: keep its round ends
        list.setBackground(M3Style.round(M3Style.surfaceHigh, 22));
        TextView head = text(10, M3Style.flex(650, 100));
        head.setText("Inputs");
        head.setTextColor(M3Style.onSurfaceVar);
        head.setPadding(u(12), 0, 0, u(8));
        list.addView(head);
        for (android.media.tv.TvInputInfo port : all) {
            if (!port.isPassthroughInput() || port.getParentId() != null) continue;
            try { if (port.isHidden(this)) continue; } catch (RuntimeException ignored) { }
            CharSequence l = port.loadLabel(this);
            String label = l == null ? port.getId() : l.toString();
            boolean hdmi = port.getType() == android.media.tv.TvInputInfo.TYPE_HDMI;
            if (hdmi && !label.toUpperCase(Locale.ROOT).contains("HDMI")) label = "HDMI " + label;
            CharSequence custom = com.gathin.tvhome.InputNamesBridge.tidy(port.loadCustomLabel(this));
            boolean named = custom != null && custom.length() > 0 && !custom.toString().equals(label);
            boolean device = false;
            for (android.media.tv.TvInputInfo d : all) {      // CEC devices on this port, by their own names
                if (!port.getId().equals(d.getParentId())) continue;
                device = true;
                CharSequence n = com.gathin.tvhome.InputNamesBridge.tidy(d.loadCustomLabel(this));
                if (n == null || n.length() == 0) n = named ? custom : d.loadLabel(this);
                addInputRow(list, n == null || n.length() == 0 ? label : n + " · " + label, state(tim, d.getId()), d.getId());
            }
            if (!device) addInputRow(list, named ? custom + " · " + label : label, state(tim, port.getId()), port.getId());
        }
        if (list.getChildCount() == 1) {
            Toast.makeText(this, "This TV doesn't list any inputs", Toast.LENGTH_SHORT).show();
            return;
        }
        inputsMenu = new android.widget.PopupWindow(list, u(250), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        inputsMenu.setElevation(u(12));
        inputsMenu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        inputsMenu.showAsDropDown(topLeft.equals(M3Data.TL_NONE) ? tabBar : inputsBtn, 0, u(8));
        list.getChildAt(1).requestFocus();
    }

    private static int state(android.media.tv.TvInputManager tim, String id) {
        try { return tim.getInputState(id); } catch (RuntimeException e) { return -1; }
    }

    private void addInputRow(LinearLayout list, String label, int state, String inputId) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(u(12), 0, u(14), 0);
        row.setFocusable(true);
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.m3_ic_input);
        row.addView(ic, new LinearLayout.LayoutParams(u(14), u(14)));
        TextView name = text(12, M3Style.flex(680, 100));
        name.setText(label);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = u(10);
        row.addView(name, np);
        TextView st = text(9, M3Style.flex(520, 100));
        st.setText(state == android.media.tv.TvInputManager.INPUT_STATE_CONNECTED ? "On"
                : state == android.media.tv.TvInputManager.INPUT_STATE_CONNECTED_STANDBY ? "Standby"
                : state == android.media.tv.TvInputManager.INPUT_STATE_DISCONNECTED ? "Nothing on" : "");
        row.addView(st);
        Runnable paint = () -> {
            boolean f = row.isFocused();
            row.setBackground(f ? M3Style.round(M3Style.primary, 99) : null);
            int fg = f ? M3Style.onPrimary : M3Style.onSurface;
            name.setTextColor(fg);
            ic.setImageTintList(ColorStateList.valueOf(fg));
            st.setTextColor(f ? M3Style.onPrimary : M3Style.onSurfaceVar);
        };
        row.setOnFocusChangeListener((v, has) -> { paint.run(); M3Style.springScale(v, has ? 1.04f : 1f); });
        row.setOnClickListener(v -> {
            if (inputsMenu != null) inputsMenu.dismiss();
            openInput(inputId);
        });
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, u(34));
        lp.topMargin = u(2);
        list.addView(row, lp);
    }

    /**
     * Switches to an input through the TV's own app. Other apps can claim the same link too (TiviMate does), and
     * with two Android would ask which to use, so a system app that handles it is picked first.
     */
    private void openInput(String inputId) {
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(
                android.media.tv.TvContract.buildChannelUriForPassthroughInput(inputId), "vnd.android.cursor.item/channel");
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(view, 0)) {
            if (r.activityInfo == null || (r.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0) continue;
            launch(new Intent(view).setClassName(r.activityInfo.packageName, r.activityInfo.name));
            return;
        }
        launch(view);
    }

    private int u(float v) { return M3Style.u(v); }

    private TextView text(float sizeUnits, android.graphics.Typeface tf) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(sizeUnits));
        t.setTypeface(tf);
        t.setTextColor(M3Style.onSurface);
        t.setIncludeFontPadding(false);
        return t;
    }

    private Drawable icon(int res) {
        Drawable d = getDrawable(res);
        return d == null ? null : d.mutate();
    }

    /** Re-applies the tonal scheme everywhere after a new seed. */
    private void applyPalette() {
        tabBar.setBackground(M3Style.round(M3Style.surfaceHigh, 99));
        for (TabView t : tabViews) t.paint();
        tabBar.invalidate();
        for (IconButton b : iconButtons) b.paint();
        playBtn.paint();
        holdHint.setTextColor(M3Style.onSurfaceVar);
        paintInputs();
        setHeroColor(M3Style.surfaceContainer);
        dots.invalidate();
        heroChip.setBackground(M3Style.round(M3Style.tertiaryContainer, 6));
        heroChip.setTextColor(M3Style.withAlpha(M3Style.onSurface, .95f));
        heroTitle.setTextColor(M3Style.onSurface);
        heroMeta.setTextColor(M3Style.onSurfaceVar);
        heroDesc.setTextColor(M3Style.onSurfaceVar);
        clock.setTextColor(M3Style.onSurface);
        paintWeather();
        View f = getCurrentFocus();
        if (f instanceof Card) ((Card) f).paint(true);
    }

    // ------------------------------------------------------------------ tabs and rows

    private void selectTab(int t, boolean force) {
        if (t == tab && !force && lastBuild > 0 && genre == null) return;
        if (t != tab || genre != null) {              // the new page's rows ease in
            rowsRv.animate().cancel();
            rowsRv.setAlpha(0f);
            rowsRv.animate().alpha(1f).setStartDelay(60).setDuration(320).setInterpolator(M3Motion.EASE).start();
        }
        tab = t;
        genre = null;
        showSearchUi(false);
        for (TabView v : tabViews) v.paint();
        // Room under the last row. App rows are low: with less, the last one can't reach the top and the one above is cut.
        rowsRv.setPadding(0, 0, 0, u(t == APPS_TAB ? 540 - HERO_TOP - 104 : 220));
        int gen = beginRows();
        boolean xp = M3Data.hasXperience(this);
        switch (t) {
            case 0:
                // Continue watching lives in the hero card (see loadContinue()); the rows start with the apps.
                continueRow.items = null;
                heroPage = 0;
                loadContinue(gen, false);
                int look = M3Data.homeAppKind(this);
                add(gen, "Your apps", look, () -> {
                    List<String> installed = M3Data.appPackages(this), mine = M3Data.homeAppsOf(this, installed);
                    List<Item> all = M3Data.apps(this, look == M3Data.CIRCLE, mine), l = new ArrayList<>();
                    for (String pkg : mine)
                        for (Item it : all) if (pkg.equals(it.subtitle)) { l.add(it); break; }
                    Item more = new Item();
                    more.title = "All apps";
                    more.meta = installed.size() + " apps";
                    more.description = "Every app on this TV.";
                    more.action = "apps";
                    l.add(more);
                    return l;
                }).note = "Hold OK to change";
                if (xp) {                             // each can be hidden in Launcher settings
                    if (row("row_movies")) addTitles(gen, "For you · Movies", "movie", "recs_movies_for_you", 0).note = "Picked by Xperience";
                    if (row("row_shows")) addTitles(gen, "For you · Shows", "series", "recs_series_for_you", 0).note = "Picked by Xperience";
                    if (row("row_genres")) addGenres(gen, "Browse by genre");
                    if (row("row_top_movies")) addTitles(gen, "Top 10 movies today", "movie", "snoak_top100_movies", 10);
                    if (row("row_more_movies")) addTitles(gen, "More like what you watched", "movie", "recs_recent_1_movies", 0).note = "From your history";
                    if (row("row_top_shows")) addTitles(gen, "Top 10 shows today", "series", "snoak_top100_series", 10);
                    if (row("row_more_shows")) addTitles(gen, "More shows like what you watched", "series", "recs_recent_1_series", 0);
                    addOwnForYou(gen);
                }
                if (row("row_youtube")) add(gen, "YouTube · Subscriptions", M3Data.TITLE, () -> M3Data.youtubeSubscriptions(this));
                break;
            case 1:
            case 2: {
                if (!xp) break;
                if (M3Data.opt(this, "addon_order", false)) addOwnOrder(gen, t);
                else addPicks(gen, t);
                break;
            }
            case 3: {
                // What's on now in a Live TV app (Sparkle reports programme, channel and description), then the
                // channels and games the Live TV apps publish (M3Live). Selecting one tunes it.
                Item onNow = liveNow();
                liveKey = onNow == null ? null : onNow.title + "|" + onNow.meta;
                String nowPkg = onNow == null ? null : nowPlaying.pkg;
                addMany(gen, M3Live.TITLES[M3Live.RECENT], M3Data.LAND, () -> {
                    List<Row> l = M3Live.rows(this);
                    if (onNow != null && M3Data.opt(this, M3Live.KEYS[M3Live.RECENT], true)) M3Live.addOnNow(l, onNow, nowPkg);
                    return l;
                });
                add(gen, "Live TV apps", M3Data.FEATURE, () -> {
                    List<Item> l = new ArrayList<>();
                    for (String pkg : M3Data.liveApps(this)) {   // the apps chosen in setup
                        Item it = M3Data.liveApp(this, pkg);
                        if (it != null) l.add(it);
                    }
                    return l;
                });
                break;
            }
            default:
                addMany(gen, "Apps", M3Data.GRID, () -> {
                    List<Item> all = M3Data.apps(this);
                    List<Row> out = new ArrayList<>();
                    for (int i = 0; i < all.size(); i += 6) {
                        Row r = new Row(i == 0 ? "All apps" : "", M3Data.GRID);
                        if (i == 0) r.note = "Hold OK on an app to move it or add it to For you";
                        r.items = new ArrayList<>(all.subList(i, Math.min(all.size(), i + 6)));
                        out.add(r);
                    }
                    return out;
                });
        }
        endRows();
        if (t >= 3) {                       // Live and Apps start on a plain background
            backdropUrl = null;
            main.removeCallbacks(heroBackdrop);
            main.post(heroBackdrop);
        }
        if (!xp && t <= 2) {
            setHeroText(t == 0 ? "Welcome home" : TABS[t], "XPERIENCE NOT CONNECTED",
                    "Connect your Xperience add-on to see suggestions here.", null);
        } else if (t == 3 && M3Data.liveApps(this).isEmpty()) {
            setHeroText("Live TV", "LIVE TV", "No Live TV app is set up. Run setup again from Settings to pick one.", null);
        } else {
            setHeroText(TABS[t], t == 3 ? "LIVE TV" : t == APPS_TAB ? "ALL APPS" : "LOADING",
                    t == APPS_TAB ? "Everything installed on this TV, your sources first." : null, null);
        }
    }

    /** Rows of the person's own add-on shown after M3 Home's picks, and in the add-on's own order without them. */
    private static final int OWN_ROWS = 15, OWN_ROWS_ALONE = 25;
    /** What For you asks for by id: not repeated further down. */
    private static final List<String> FOR_YOU_IDS = java.util.Arrays.asList("recs_movies_for_you", "recs_series_for_you",
            "recs_recent_1_movies", "recs_recent_1_series", "snoak_top100_movies", "snoak_top100_series");

    /** M3 Home's rows for Movies (1) or Shows (2): title and catalog id. */
    private static String[][] picks(int t) {
        String s = t == 1 ? "_movies" : "_series";
        return new String[][]{{"Top 100 today", "snoak_top100" + s}, {"Trending", "trending" + s},
                {t == 1 ? "In theaters" : "Airing today", t == 1 ? "now_playing_movies" : "airing_today_series"},
                {"Netflix", "streaming_netflix" + s}, {"Prime Video", "streaming_prime" + s},
                {"JioHotstar", "streaming_jiohotstar" + s}, {"Popular", "tmdb_popular" + s}};
    }

    /** M3 Home's own rows first, those the add-on has; then the rest of the add-on's rows, in its order. */
    private void addPicks(int gen, int t) {
        java.util.Set<String> skip = new java.util.HashSet<>(FOR_YOU_IDS);
        String type = t == 1 ? "movie" : "series";
        String[][] picks = picks(t);
        for (int i = 0; i < picks.length; i++) {
            String[] c = picks[i];
            skip.add(c[1]);
            addTitles(gen, c[0], type, c[1], 0);
            if (i == 1) addGenres(gen, "Genres");
        }
        for (String[] g : M3Data.GENRES)              // these are behind the Genres tiles
            for (String k : new String[]{"", "_toprated", "_latest"})
                skip.add("genre_" + g[0] + k + (t == 1 ? "_movies" : "_series"));
        addOwn(gen, all -> all == null ? null : M3Data.forTab(all, t, skip, OWN_ROWS), null);
    }

    /** Only the add-on's rows, in its order. M3 Home's rows when the add-on can't be read. */
    private void addOwnOrder(int gen, int t) {
        addOwn(gen, all -> all == null ? null : M3Data.forTab(all, t, java.util.Collections.emptySet(), OWN_ROWS_ALONE),
                () -> { addPicks(gen, t); rowsAdapter.notifyDataSetChanged(); });
    }

    /**
     * For you: the add-on's mixed lists (neither only movies nor only shows). An add-on with none of the lists For
     * you asks for by id gives its first few rows here too, so the page isn't left with apps alone.
     */
    private void addOwnForYou(int gen) {
        addOwn(gen, all -> {
            if (all == null) return null;
            java.util.Set<String> skip = new java.util.HashSet<>(FOR_YOU_IDS);
            List<M3Data.Catalog> l = M3Data.forTab(all, 0, skip, OWN_ROWS);
            for (M3Data.Catalog c : all) if (skip.contains(c.id)) return l;
            l.addAll(0, M3Data.forTab(all, 2, skip, 3));
            l.addAll(0, M3Data.forTab(all, 1, skip, 3));
            return l;
        }, null);
    }

    /** Adds the rows pick chooses from the add-on's catalogs, where they stand now, once its manifest is read. */
    private void addOwn(int gen, java.util.function.Function<List<M3Data.Catalog>, List<M3Data.Catalog>> pick, Runnable unread) {
        Row placeholder = new Row("From your add-on", M3Data.TITLE);
        rows.add(placeholder);
        M3Work.run(M3Work.DATA, () -> {
            if (gen != generation) return;
            List<M3Data.Catalog> got = pick.apply(M3Data.catalogs(this));
            main.post(() -> {
                if (gen != generation) return;
                int at = rows.indexOf(placeholder);
                if (at < 0) return;
                rows.remove(at);
                rowsAdapter.notifyItemRemoved(at);
                if (got == null) { if (unread != null) unread.run(); return; }
                List<Row> added = new ArrayList<>();
                for (M3Data.Catalog c : got) added.add(new Row(c.name, M3Data.TITLE));
                rows.addAll(at, added);
                rowsAdapter.notifyItemRangeInserted(at, added.size());
                for (int i = 0; i < got.size(); i++) {
                    M3Data.Catalog c = got.get(i);
                    loadTitles(gen, added.get(i), c.type, c.id, 0);
                }
            });
        });
    }

    /** A genre's movie and show rows, opened from its tile. Back returns to the tab. */
    private void openGenre(Item g) {
        int gen = beginRows();
        genre = g;
        showSearchUi(false);
        String k = g.genre, name = g.title;
        String[][] cats = {{name + " movies", "movie", "genre_" + k + "_movies"},
                {"Top rated " + name.toLowerCase(Locale.ROOT) + " movies", "movie", "genre_" + k + "_toprated_movies"},
                {name + " shows", "series", "genre_" + k + "_series"},
                {"Latest " + name.toLowerCase(Locale.ROOT) + " movies", "movie", "genre_" + k + "_latest_movies"},
                {"Top rated " + name.toLowerCase(Locale.ROOT) + " shows", "series", "genre_" + k + "_toprated_series"},
                {"Latest " + name.toLowerCase(Locale.ROOT) + " shows", "series", "genre_" + k + "_latest_series"}};
        for (String[] c : cats) addTitles(gen, c[0], c[1], c[2], 0);
        endRows();
        setHeroText(name, "GENRE", "Movies and shows from your Xperience catalogs. Back returns to " + TABS[tab] + ".", null);
        main.post(() -> rowsRv.requestFocus());
    }

    // ------------------------------------------------------------------ search

    /** The search field: a tonal pill with a primary ring on focus. Typing searches as you go. */
    private void buildSearchField(LinearLayout hero) {
        searchField = new android.widget.EditText(this);
        searchField.setSingleLine(true);
        searchField.setHint("Movies, shows and apps");
        searchField.setTypeface(M3Style.flex(620, 100));
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(14));
        searchField.setTextColor(M3Style.onSurface);
        searchField.setHintTextColor(M3Style.onSurfaceVar);
        searchField.setPadding(u(16), 0, u(16), 0);
        searchField.setGravity(Gravity.CENTER_VERTICAL);
        searchField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        android.graphics.drawable.Drawable ic = getDrawable(R.drawable.m3_ic_search);
        if (ic != null) {
            ic = ic.mutate();
            ic.setTint(M3Style.onSurfaceVar);
            ic.setBounds(0, 0, u(16), u(16));
            searchField.setCompoundDrawablesRelative(ic, null, null, null);
            searchField.setCompoundDrawablePadding(u(10));
        }
        android.graphics.drawable.GradientDrawable bg = M3Style.round(M3Style.surfaceHigh, 99);
        searchField.setBackground(bg);
        searchField.setOnFocusChangeListener((v, has) -> {
            bg.setStroke(has ? u(2.5f) : 0, M3Style.primary);
            if (has) setHeroShown(true);
        });
        searchField.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                main.removeCallbacks(searchRun);
                main.postDelayed(searchRun, 600);
            }
        });
        searchField.setOnEditorActionListener((v, action, ev) -> {
            main.removeCallbacks(searchRun);
            runSearch(true);
            hideKeyboard();
            return true;
        });
        searchField.setVisibility(View.GONE);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(u(380), u(44));
        sp.topMargin = u(16);
        hero.addView(searchField, sp);
    }

    private void openSearch() {
        if (genre == SEARCH) { searchField.requestFocus(); showKeyboard(); return; }
        beginRows();
        genre = SEARCH;
        lastQuery = null;
        endRows();
        setHeroText("Search", "SEARCH", null, null);
        showSearchUi(true);
        searchField.setText("");
        main.post(() -> { searchField.requestFocus(); showKeyboard(); });
    }

    /** A title without a description: its space is kept in the full-bleed layout, closed up in the card. */
    private int noDesc() { return full ? View.INVISIBLE : View.GONE; }

    /** The hero card's text column becomes the search field, or goes back to title, meta and buttons. */
    private void showSearchUi(boolean on) {
        if (searchField == null) return;
        if (!on && searchField.getVisibility() != View.VISIBLE) return;
        searchField.setVisibility(on ? View.VISIBLE : View.GONE);
        heroMetaRow.setVisibility(on ? View.GONE : View.VISIBLE);
        heroDesc.setVisibility(on ? View.GONE : noDesc());
        heroButtons.setVisibility(on ? View.GONE : View.INVISIBLE);
        if (!on) { main.removeCallbacks(searchRun); hideKeyboard(); }
    }

    /** Apps, then movies and shows from Xperience, for what is typed (two letters or more). */
    private void runSearch(boolean force) {
        if (genre != SEARCH) return;
        String q = searchField.getText().toString().trim();
        if (!force && q.equals(lastQuery)) return;
        lastQuery = q;
        int gen = beginRows();
        if (q.length() >= 2) {
            add(gen, "Apps", M3Data.APP, () -> M3Data.searchApps(this, q));
            add(gen, "Movies", M3Data.TITLE, () -> M3Data.search(this, "movie", q));
            add(gen, "Shows", M3Data.TITLE, () -> M3Data.search(this, "series", q));
        }
        rowsAdapter.notifyDataSetChanged();
        rowsRv.scrollToPosition(0);
        heroChip.setText(q.length() >= 2 ? "RESULTS FOR \u201C" + q.toUpperCase(Locale.ROOT) + "\u201D" : "SEARCH");
    }

    private void showKeyboard() {
        android.view.inputmethod.InputMethodManager im =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.showSoftInput(searchField, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager im =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
    }

    private int beginRows() {
        int gen = ++generation;
        lastBuild = System.currentTimeMillis();
        rows.clear();
        focusedRow = -1;
        heroItem = null;
        heroRow = null;
        return gen;
    }

    private void endRows() {
        rowsAdapter.notifyDataSetChanged();
        rowsRv.scrollToPosition(0);
        heroButtons.setVisibility(View.INVISIBLE);
        setHeroShown(true);
    }

    private static List<Item> top(List<Item> l, int n) { return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l; }

    private Row add(int gen, String title, int kind, Supplier<List<Item>> load) {
        Row r = new Row(title, kind);
        rows.add(r);
        load(gen, r, load);
        return r;
    }

    /** A row of the add-on's titles; most: how many at most, 0 for all. */
    private Row addTitles(int gen, String title, String type, String catalog, int most) {
        Row r = new Row(title, M3Data.TITLE);
        rows.add(r);
        loadTitles(gen, r, type, catalog, most);
        return r;
    }

    private void loadTitles(int gen, Row r, String type, String catalog, int most) {
        loadSaved(gen, r, () -> M3Data.fresh(this, type, catalog), cached -> {
            List<Item> l = M3Data.xperience(this, type, catalog, cached);
            return most > 0 ? top(l, most) : l;
        });
    }

    private void addGenres(int gen, String title) {
        Row r = new Row(title, M3Data.GENRE);
        rows.add(r);
        loadSaved(gen, r, () -> M3Data.genresFresh(this), cached -> M3Data.genres(this, cached));
    }

    /**
     * Shows a row's saved copy at once, whatever its age. An old one is then fetched again behind every other row's
     * saved copy, and takes its place, unless it's the same or you are on that row by then.
     */
    private void loadSaved(int gen, Row r, java.util.function.BooleanSupplier fresh, java.util.function.Function<Boolean, List<Item>> read) {
        M3Work.run(M3Work.DATA, () -> {
            if (gen != generation) return;
            boolean done = fresh.getAsBoolean();
            List<Item> saved = read.apply(true);
            if (!saved.isEmpty()) main.post(() -> fill(gen, r, saved));
            if (done && !saved.isEmpty()) return;
            M3Work.run(M3Work.DATA, () -> {
                if (gen != generation) return;
                List<Item> now = null;
                try {
                    now = read.apply(false);
                } finally {
                    List<Item> got = now;
                    main.post(() -> {
                        if (saved.isEmpty()) fill(gen, r, got);
                        else if (got != null && !got.isEmpty() && !M3Data.sameTitles(saved, got) && !onRow(r)) fill(gen, r, got);
                    });
                }
            });
        });
    }

    /** You are on this row, or the hero shows one of its titles. */
    private boolean onRow(Row r) {
        View f = getCurrentFocus();
        return f instanceof Card && ((Card) f).row == r || heroRow == r && playBtn.isFocused();
    }

    /** Fills a row that is already in the list; takes it out when it has nothing. */
    private void load(int gen, Row r, Supplier<List<Item>> load) {
        M3Work.run(M3Work.DATA, () -> {
            if (gen != generation) return;
            List<Item> items = null;
            try {
                items = load.get();
            } finally {                               // also when it failed: no row is left loading for ever
                List<Item> got = items;
                main.post(() -> fill(gen, r, got));
            }
        });
    }

    private void fill(int gen, Row r, List<Item> items) {
        if (gen != generation) return;
        int i = rows.indexOf(r);
        if (i < 0) return;
        if (items == null || items.isEmpty()) {
            rows.remove(i);
            rowsAdapter.notifyItemRemoved(i);
        } else {
            r.items = items;
            rowsAdapter.notifyItemChanged(i);
            if (heroItem == null || i == 0) maybeFirstHero();
        }
    }

    private void addMany(int gen, String title, int kind, Supplier<List<Row>> load) {
        Row placeholder = new Row(title, kind);
        rows.add(placeholder);
        M3Work.run(M3Work.DATA, () -> {
            if (gen != generation) return;
            List<Row> read = new ArrayList<>();
            try {
                read = load.get();
            } finally {
                List<Row> got = read;
                main.post(() -> {
                    if (gen != generation) return;
                    int i = rows.indexOf(placeholder);
                    if (i < 0) return;
                    rows.remove(i);
                    rows.addAll(i, got);
                    rowsAdapter.notifyDataSetChanged();
                    maybeFirstHero();
                });
            }
        });
    }

    /** Before anything is focused, the hero shows the first title of the first loaded row. */
    private void maybeFirstHero() {
        if (getCurrentFocus() instanceof Card || genre == SEARCH) return;
        // On For you the hero belongs to Continue watching, unless Nuvio has nothing in it.
        if (tab == 0 && genre == null && (continueRow.items == null || !continueRow.items.isEmpty())) return;
        for (Row r : rows)
            if (r.items != null && !r.items.isEmpty() && !M3Data.isApp(r.kind)) { setHero(r.items.get(0), r); return; }
    }

    private void refreshContinueWatching() {
        if (tab == 0 && genre == null) loadContinue(generation, true);
    }

    // ------------------------------------------------------------------ now playing

    private boolean row(String key) { return M3Data.opt(this, key, true); }

    /** The programme playing (or paused) in a Live TV app, as the Live tab's first hero page; null if none. */
    private Item liveNow() {
        NowPlaying np = nowPlaying;
        if (np == null || !np.active() || !M3Data.liveApps(this).contains(np.pkg)) return null;
        Item it = new Item();
        it.title = np.title;
        it.meta = np.artist;                          // Sparkle: the channel's name
        it.description = np.album;                    // and the programme's description
        it.chip = (np.playing ? "ON NOW" : "PAUSED") + " · " + String.valueOf(np.appLabel).toUpperCase(Locale.ROOT);
        it.playLabel = "Watch";
        it.channelLogo = true;
        it.intent = it.play = M3Data.launchIntent(this, np.pkg);
        if (it.play != null) it.play.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return it;
    }

    /**
     * Starts Now Playing once the launcher has notification access, granted once over ADB with
     * cmd notification allow_listener com.gathin.tvhome/com.gathin.tvhome.m3.MediaListener (Android keeps it across
     * updates). Writing enabled_notification_listeners does not work on Android 14, so the launcher can't grant it.
     */
    private void startNowPlaying() {
        if (!nowEnabled) return;                      // switched off in Launcher settings
        if (nowPlaying == null) nowPlaying = new NowPlaying(this, main, np -> onNowPlaying());
        if (nowStarted) { nowPlaying.refresh(); return; }
        nowStarted = nowPlaying.start();
    }

    private String nowChip() {
        String app = nowPlaying.appLabel == null ? "" : " · " + nowPlaying.appLabel.toUpperCase(Locale.ROOT);
        return (nowPlaying.playing ? "NOW PLAYING" : "PAUSED") + app;
    }

    /** Now Playing leads the hero while it plays; paused, it waits after Continue watching. */
    private void rebuildContinue() {
        List<Item> l = new ArrayList<>(watchItems);
        if (nowPlaying != null && nowPlaying.active()) {
            if (nowPlaying.playing) l.add(0, nowItem); else l.add(nowItem);
        }
        continueRow.items = l;
    }

    /** A session started, changed track, paused or ended: update the hero's Now Playing page. */
    private void onNowPlaying() {
        NowPlaying np = nowPlaying;
        boolean on = np.active();
        main.removeCallbacks(mediaTick);
        main.post(mediaTick);
        String key = on ? "media:" + np.pkg + "|" + np.title + "|" + np.artist + "|" + System.identityHashCode(np.art) : null;
        boolean sameTrack = key != null && key.equals(nowKey);
        nowKey = key;
        if (on) {
            nowItem.title = np.title;
            nowItem.meta = np.artist;
            nowItem.description = np.album;
            nowItem.progress = np.progress();
            nowItem.backdrop = key;
            nowItem.wide = null;
        }
        if (on && np.playing && np.artist != null && M3Data.liveApps(this).contains(np.pkg))
            M3Data.seen(this, np.artist);             // Sparkle: artist is the channel's name
        if (tab == 3 && genre == null && heroShown
                && (searchField == null || searchField.getVisibility() != View.VISIBLE)) {
            Item now = liveNow();
            String k = now == null ? null : now.title + "|" + now.meta;
            if (!java.util.Objects.equals(k, liveKey)) selectTab(3, true);
            return;
        }
        if (tab != 0 || genre != null || continueRow.items == null && !on) return;
        boolean was = continueRow.items != null && continueRow.items.contains(nowItem);
        boolean wasFront = was && continueRow.items.indexOf(nowItem) == 0;
        rebuildContinue();
        List<Item> all = continueRow.items;
        if (on && np.playing && !wasFront) {         // music started (or resumed): bring it to the front
            heroPage = 0;
            if (heroItem == nowItem && sameTrack) {   // resumed while shown: no fade, just chip and button
                heroChip.setText(nowChip());
                setHeroButtons(nowItem);
                updateNowWave();
                dots.set(0, all.size());
            } else {
                heroItem = null;
                setHero(nowItem, continueRow);
            }
        } else if (on && !np.playing && (!was || wasFront)) {   // paused: it moves after Continue watching
            if (heroItem == nowItem) {
                heroPage = all.indexOf(nowItem);
                heroChip.setText(nowChip());
                setHeroButtons(nowItem);
                updateNowWave();
            } else if (heroItem != null) {
                heroPage = Math.max(0, all.indexOf(heroItem));
            }
            dots.set(heroPage, all.size());
        } else if (!on && was) {                      // it ended: back to Continue watching, or the first row
            if (heroItem == nowItem) {
                heroPage = 0;
                heroItem = null;
                if (all.isEmpty()) maybeFirstHero(); else setHero(all.get(0), continueRow);
            } else {
                heroPage = Math.max(0, all.indexOf(heroItem));
                dots.set(heroPage, all.size());
            }
        } else if (on && heroItem == nowItem) {
            if (sameTrack) {                          // play/pause: chip, button and wave only, no fade
                heroChip.setText(nowChip());
                setHeroButtons(nowItem);
                updateNowWave();
            } else {
                heroItem = null;
                setHero(nowItem, continueRow);
            }
        }
    }

    /** 0: play or pause, 1: open the app, 2: next track. */
    private void mediaControl(int what) {
        android.media.session.MediaController c = nowPlaying == null ? null : nowPlaying.controller;
        if (c == null) return;
        try {
            if (what == 0) {
                if (nowPlaying.playing) c.getTransportControls().pause(); else c.getTransportControls().play();
            } else if (what == 2) {
                c.getTransportControls().skipToNext();
            } else {
                nowPlaying.open(this);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't reach " + nowPlaying.appLabel, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * The Now Playing artwork for the hero: the cover filling the area, darkened, with the cover itself as a
     * rounded square on the right, in the hero's proportions so bake() crops nothing.
     */
    private Bitmap mediaCanvas(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        int w = 960, h = full ? 540 : Math.round(960f * HERO_H / ART_W);
        Bitmap out = Bitmap.createBitmap(Math.round(w * K), Math.round(h * K), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.scale(K, K);                                // laid out in units, drawn at screen resolution
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float s = Math.max(w / (float) cover.getWidth(), h / (float) cover.getHeight());
        float bw = cover.getWidth() * s, bh = cover.getHeight() * s;
        c.drawBitmap(cover, null, new android.graphics.RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2), p);
        c.drawColor(Color.argb(175, 0, 0, 0));
        float size = h * .74f, right = w - h * .13f, top = (h - size) / 2;
        if (full) {                                   // in the hero area (canvas px = layout units), on the right
            size = HERO_H * .74f;
            right = w - 48 - HERO_H * .13f;
            top = HERO_TOP + (HERO_H - size) / 2;
        }
        android.graphics.RectF box = new android.graphics.RectF(right - size, top, right, top + size);
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.argb(120, 0, 0, 0));
        shadow.setMaskFilter(new android.graphics.BlurMaskFilter(size * .06f, android.graphics.BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(new android.graphics.RectF(box.left, box.top + size * .03f, box.right, box.bottom + size * .03f),
                size * .14f, size * .14f, shadow);
        android.graphics.BitmapShader sh = new android.graphics.BitmapShader(cover,
                android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        float cs = Math.max(size / cover.getWidth(), size / cover.getHeight());
        m.setScale(cs, cs);
        m.postTranslate(box.left - (cover.getWidth() * cs - size) / 2, box.top - (cover.getHeight() * cs - size) / 2);
        sh.setLocalMatrix(m);
        Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cp.setShader(sh);
        c.drawRoundRect(box, size * .14f, size * .14f, cp);
        return out;
    }

    /**
     * A channel's hero art: a dark field with the logo on a rounded tile on the right, where Now Playing puts a
     * cover. The field takes a little of the logo's colour so the palette follows the channel.
     */
    private Bitmap logoCanvas(Bitmap logo, boolean card) {
        if (logo == null) return null;
        int w = 960, h = full ? 540 : Math.round(960f * HERO_H / ART_W);
        Bitmap out = Bitmap.createBitmap(Math.round(w * K), Math.round(h * K), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.scale(K, K);
        Bitmap tiny = Bitmap.createScaledBitmap(logo, 1, 1, true);
        int avg = tiny.getPixel(0, 0);
        tiny.recycle();
        c.drawColor(Color.rgb(16 + Color.red(avg) / 10, 17 + Color.green(avg) / 10, 20 + Color.blue(avg) / 10));
        float size = h * .62f, right = w - h * .13f, top = (h - size) / 2;
        if (full) {
            size = HERO_H * .62f;
            right = w - 48 - HERO_H * .13f;
            top = HERO_TOP + (HERO_H - size) / 2;
        }
        float bw = size * 16f / 9f;
        android.graphics.RectF box = new android.graphics.RectF(right - bw, top, right, top + size);
        if (card) {
            android.graphics.BitmapShader sh = new android.graphics.BitmapShader(logo,
                    android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
            android.graphics.Matrix m = new android.graphics.Matrix();
            float cs = Math.max(bw / logo.getWidth(), size / logo.getHeight());
            m.setScale(cs, cs);
            m.postTranslate(box.centerX() - logo.getWidth() * cs / 2, box.centerY() - logo.getHeight() * cs / 2);
            sh.setLocalMatrix(m);
            Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            cp.setShader(sh);
            c.drawRoundRect(box, size * .1f, size * .1f, cp);
        } else if (M3Images.logoDark(logo)) {        // a dark logo needs a light tile; the rest sit on the field
            Paint tile = new Paint(Paint.ANTI_ALIAS_FLAG);
            tile.setColor(0xFFEDEEF2);
            c.drawRoundRect(box, size * .16f, size * .16f, tile);
            M3Images.drawFitted(c, logo, box.centerX(), box.centerY(), bw * .7f, size * .6f);
        } else {
            M3Images.drawFitted(c, logo, box.centerX(), box.centerY(), bw * .9f, size * .8f);
        }
        return out;
    }

    /** Nuvio's Continue watching, shown one title at a time in the hero card. */
    private void loadContinue(int gen, boolean keepPage) {
        M3Work.run(M3Work.DATA, () -> {
            List<Item> l = M3Data.nuvioContinue(this);
            main.post(() -> {
                if (gen != generation || tab != 0 || genre != null) return;
                Item shown = heroItem;
                watchItems = l;
                rebuildContinue();
                List<Item> all = continueRow.items;
                if (all.isEmpty()) { maybeFirstHero(); return; }
                if (!keepPage || heroPage >= all.size()) heroPage = 0;
                if (shown == null || !keepPage || !String.valueOf(shown.title).equals(all.get(heroPage).title)) heroItem = null;
                setHero(all.get(heroPage), continueRow);
            });
        });
    }

    /** True while the hero is For you's Continue watching card rather than following focus. */
    private boolean pinnedHero() {
        return tab == 0 && genre == null && continueRow.items != null && !continueRow.items.isEmpty();
    }

    private void pageHero(int d) {
        Row r = pinnedHero() ? continueRow : heroRow;
        if (r == null || r.items == null || M3Data.isApp(r.kind) || r.items.size() < 2) return;
        int n = r.items.size();
        int at = r == continueRow ? heroPage : Math.max(0, r.items.indexOf(heroItem));
        at = ((at + d) % n + n) % n;
        if (r == continueRow) heroPage = at;
        setHero(r.items.get(at), r);
        main.removeCallbacks(heroAdvance);
        if (advanceMs > 0) main.postDelayed(heroAdvance, advanceMs);
    }

    private void scrollTop() {
        snapTo(0);
        focusedRow = -1;
        tabViews.get(tab).requestFocus();
    }

    /** Scrolls so row r starts exactly at the top of the list area (also undoes a scroll left half-way). */
    private void snapTo(int r) {
        // The row is laid out (focus is on it, or the top row): glide straight to it from wherever the list is now,
        // so presses in quick succession hand over to one another instead of restarting a search that overshoots.
        RecyclerView.ViewHolder vh = rowsRv.findViewHolderForAdapterPosition(r);
        if (vh != null) {
            int dy = vh.itemView.getTop() - rowsRv.getPaddingTop();
            if (dy == 0) { rowsRv.stopScroll(); return; }
            int ms = Math.min(320, 160 + Math.abs(dy) / Math.max(1, u(4)));
            rowsRv.smoothScrollBy(0, dy, SCROLL_EASE, ms);
            return;
        }
        rowsRv.stopScroll();
        LinearSmoothScroller s = new LinearSmoothScroller(this) {
            @Override protected int getVerticalSnapPreference() { return SNAP_TO_START; }
            @Override protected float calculateSpeedPerPixel(android.util.DisplayMetrics dm) { return 90f / dm.densityDpi; }
        };
        s.setTargetPosition(r);
        if (rowsRv.getLayoutManager() != null) rowsRv.getLayoutManager().startSmoothScroll(s);
    }

    // ------------------------------------------------------------------ focus and hero

    private void onFocus(View now) {
        if (!(now instanceof Card)) {
            if (now != null) setHeroShown(true);   // tabs, top buttons, hero buttons
            return;
        }
        Card c = (Card) now;
        if (c.item != null && !pinnedHero() && genre != SEARCH) { focusPick = true; setHero(c.item, c.row); focusPick = false; }
        int r = rows.indexOf(c.row);
        if (r >= 0 && r != focusedRow) {
            focusedRow = r;
            snapTo(r);
        }
        setHeroShown(r <= 0);
    }

    /**
     * The hero card shows while the first row (or anything above it) has focus. Past that it slides up out of
     * view and the rows slide up into its place, with the expressive spatial spring.
     */
    private void setHeroShown(boolean show) {
        if (show == heroShown) return;
        heroShown = show;
        M3Style.slide(heroCard, show ? 0 : -u(HERO_H + 12));
        M3Style.slide(rowsRv, show ? 0 : -u(ROWS_TOP));
        if (full) fullBg.animate().alpha(show ? 1f : 0f).setDuration(show ? 380 : 260).start();
        if (show) {                                   // catch up with the artwork skipped while hidden
            main.removeCallbacks(heroBackdrop);
            main.postDelayed(heroBackdrop, 200);
        }
    }

    private void setHero(Item it, Row row) {
        if (it == heroItem) return;
        heroItem = it;
        String chip = row == null ? null : row.kind == M3Data.FEATURE ? "LIVE TV" : row.title.toUpperCase(Locale.ROOT);
        if (it.chip != null) chip = it.chip;
        if (it == nowItem) chip = nowChip();
        String c = chip;
        lookUpLogo(it);
        // The title, its details and the page dots change with the artwork, not before it: they wait for the
        // new picture's cross-fade (showBackground()), or at most TEXT_WAIT_MS when the picture is slow.
        Runnable text = () -> {
            dissolveText();
            applyHeroText(it.title, c, it.description, it.meta != null ? it.meta : it.subtitle);
            showLogo(logoBmp, it.title);
            if (heroItem == it) setHeroButtons(it);
            heroRow = row;                            // after applyHeroText(), which clears it
            heroWave.progress = Math.max(0, it.progress);
            heroWave.setVisibility(it.progress > 0 ? View.VISIBLE : View.GONE);
            dots.set(row == null || row.items == null ? 0 : row.items.indexOf(it), row == null || row.items == null ? 0 : row.items.size());
        };
        if (heroButtons.getVisibility() != View.VISIBLE) setHeroButtons(it);   // else it changes with the title
        heroRow = row;                                // paging works from the new title at once
        String url = it.backdrop != null ? it.backdrop : it.wide;
        if (row != null && M3Data.isApp(row.kind)) url = null;     // apps keep the current backdrop
        else { backdropUrl = url; backdropSeeds = !focusPick; }
        main.removeCallbacks(heroTextTimeout);
        if (url == null || url.equals(composedUrl) || !heroShown) {
            heroTextPending = null;
            heroTextUrl = null;
            if (logoReady) text.run(); else onLogo = text;
        } else {
            heroTextPending = text;
            heroTextUrl = url;
            main.postDelayed(heroTextTimeout, TEXT_WAIT_MS);
        }
        if (url != null || row == null || !M3Data.isApp(row.kind)) {
            main.removeCallbacks(heroBackdrop);
            main.postDelayed(heroBackdrop, 280);   // wait for focus to settle before fetching a big picture
        }
    }

    /** Leaves a picture of the title and its details in their place to fade out, while the next ones fade in over it. */
    private void dissolveText() {
        View block = heroText;
        int h = heroDesc.getBottom();
        if (block.getWidth() == 0 || h <= 0 || heroChip.getVisibility() != View.VISIBLE) return;
        Bitmap was;
        try {
            was = Bitmap.createBitmap(block.getWidth(), h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(was);
            c.clipRect(0, 0, block.getWidth(), h);
            block.draw(c);
        } catch (IllegalArgumentException | OutOfMemoryError e) { return; }   // it just changes, as before
        android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(getResources(), was);
        d.setBounds(0, 0, block.getWidth(), h);
        block.getOverlay().clear();
        block.getOverlay().add(d);
        ValueAnimator out = ValueAnimator.ofInt(255, 0);
        out.setDuration(220);
        out.addUpdateListener(a -> d.setAlpha((int) a.getAnimatedValue()));
        out.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { block.getOverlay().remove(d); }
        });
        out.start();
        for (View v : new View[]{heroChip, heroMetaRow, heroDesc}) {
            v.animate().cancel();
            v.setAlpha(0f);
            v.animate().alpha(1f).setDuration(300).start();
        }
    }

    /** Play (or Resume / Open / Browse), shown only when the title has somewhere to go; the rest is in showHeroMenu(). */
    private void setHeroButtons(Item it) {
        holdHint.setVisibility(hasHeroMenu(it) ? View.VISIBLE : View.GONE);
        if (it == nowItem && nowPlaying != null) {
            playBtn.setIcon(nowPlaying.playing ? R.drawable.m3_ic_pause : R.drawable.m3_ic_play);
            playBtn.setText(nowPlaying.playing ? "Pause" : "Play");
            heroButtons.setVisibility(View.VISIBLE);
            return;
        }
        boolean play = it.play != null || it.action != null;
        playBtn.setIcon(play ? R.drawable.m3_ic_play : R.drawable.m3_ic_info);
        playBtn.setText(!play ? "Details" : it.playLabel != null ? it.playLabel
                : "genre".equals(it.action) || "apps".equals(it.action) ? "Browse"
                : it.progress > 0 ? "Resume" : it.details == null ? "Open" : "Play");
        heroButtons.setVisibility(play || it.details != null ? View.VISIBLE : View.INVISIBLE);
    }

    /** Details is worth a menu row only when OK does something else. */
    private static boolean detailsInMenu(Item it) {
        return it.details != null && it.play != it.details && (it.play != null || it.action != null);
    }

    private boolean hasHeroMenu(Item it) { return it == nowItem || detailsInMenu(it) || it.trailer != null; }

    /** Holding OK on the hero: Details and Trailer, or for Now Playing its app and the next track. */
    private boolean showHeroMenu() {
        Item it = heroItem;
        if (it == null || !hasHeroMenu(it)) return false;
        LinearLayout list = menuList(it.title);
        if (it == nowItem) {
            if (nowPlaying == null) return false;
            addMenuRow(list, R.drawable.m3_ic_open, "Open " + nowPlaying.appLabel, null, () -> mediaControl(1));
            addMenuRow(list, R.drawable.m3_ic_next, "Next track", null, () -> mediaControl(2));
        } else {
            if (detailsInMenu(it)) addMenuRow(list, R.drawable.m3_ic_info, "Details", null, () -> launch(it.details));
            if (it.trailer != null) addMenuRow(list, R.drawable.m3_ic_movie, "Trailer", null, () -> launch(it.trailer));
        }
        popMenu(list, playBtn);
        return true;
    }

    /** Sets the hero's text now, dropping any title still waiting for its artwork. */
    private void setHeroText(String title, String chip, String desc, String meta) {
        main.removeCallbacks(heroTextTimeout);
        heroTextPending = null;
        heroTextUrl = null;
        if (!artWaits) onLogo = null;                 // a title still waiting for its logo: no longer wanted
        applyHeroText(title, chip, desc, meta);
    }

    /** Starts finding it's logo. Its picture and title wait for the answer, for LOGO_WAIT_MS at most. */
    private void lookUpLogo(Item it) {
        main.removeCallbacks(logoTimeout);
        if (artWaits) composedUrl = "";               // the last picture was held back and is now dropped
        artWaits = false;
        onLogo = null;
        logoBmp = null;
        logoReady = !logosOn || it.logo == null;
        if (logoReady) return;
        main.postDelayed(logoTimeout, LOGO_WAIT_MS);
        M3Images.heroLogo(it.logo, u(LOGO_W), u(LOGO_H), b -> {
            if (heroItem != it || logoReady) return;
            logoBmp = b;
            logoSettled();
        });
    }

    private void logoSettled() {
        main.removeCallbacks(logoTimeout);
        logoReady = true;
        artWaits = false;
        Runnable r = onLogo;
        onLogo = null;
        if (r != null) r.run();
    }

    /** Puts the logo where the title goes, as big as LOGO_W x LOGO_H allows, or takes it away (null). */
    private void showLogo(Bitmap b, String title) {
        heroLogo.animate().cancel();
        heroLogo.setImageBitmap(b);
        heroLogo.setVisibility(b == null ? View.GONE : View.VISIBLE);
        heroTitle.setVisibility(b == null ? View.VISIBLE : View.INVISIBLE);
        if (b == null) return;
        float k = Math.min(u(LOGO_W) / (float) b.getWidth(), u(LOGO_H) / (float) b.getHeight());
        android.view.ViewGroup.LayoutParams lp = heroLogo.getLayoutParams();
        lp.width = Math.round(b.getWidth() * k);
        lp.height = Math.round(b.getHeight() * k);
        heroLogo.setLayoutParams(lp);
        heroLogo.setContentDescription(title);
        heroLogo.setAlpha(0f);
        heroLogo.setTranslationY(u(6));
        heroLogo.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    /** Shows the title waiting for its artwork, if url is that artwork (null: whatever it waits for). */
    private void flushHeroText(String url) {
        Runnable r = heroTextPending;
        if (r == null || url != null && !url.equals(heroTextUrl)) return;
        main.removeCallbacks(heroTextTimeout);
        heroTextPending = null;
        heroTextUrl = null;
        r.run();
    }

    private void applyHeroText(String title, String chip, String desc, String meta) {
        showLogo(null, null);
        heroTitle.setText(title);
        heroChip.setText(chip);
        heroChip.setVisibility(chip == null ? View.INVISIBLE : View.VISIBLE);
        heroMeta.setText(meta);
        heroMeta.setVisibility(meta == null ? View.INVISIBLE : View.VISIBLE);
        heroDesc.setText(desc);
        heroDesc.setVisibility(desc == null || desc.isEmpty() ? noDesc() : View.VISIBLE);
        dots.set(0, 0);                               // setHero() puts them back for a title in a row
        heroRow = null;
        heroWave.setVisibility(View.GONE);
        heroTitle.setAlpha(0f);
        heroTitle.setTranslationY(u(6));
        heroTitle.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    private void loadBackdrop() {
        if (!heroShown) return;                       // nobody would see it; done when the hero comes back
        String url = backdropUrl;
        if (java.util.Objects.equals(url, composedUrl)) return;
        composedUrl = url;
        boolean seeds = backdropSeeds;
        if (url == null) { compose(null, seeds); return; }
        if (url.startsWith("logo:") || url.startsWith("card:")) {   // a channel: its logo on a tile, where a cover would sit
            boolean card = url.startsWith("card:");   // or the whole card its app drew
            M3Images.logoRaw(url.substring(5), u(280), u(160), logo -> {
                if (!url.equals(backdropUrl)) return;
                M3Work.run(M3Work.HERO, () -> {
                    Bitmap canvas = logoCanvas(logo, card);
                    main.post(() -> { if (url.equals(backdropUrl)) compose(canvas, seeds); });
                });
            });
            return;
        }
        if (url.startsWith("media:")) {               // Now Playing: the cover, laid out for the hero
            Bitmap cover = nowPlaying == null ? null : nowPlaying.art;
            M3Work.run(M3Work.HERO, () -> {
                Bitmap canvas = mediaCanvas(cover);
                main.post(() -> { if (url.equals(backdropUrl)) compose(canvas, seeds); });
            });
            return;
        }
        // Full colour and full screen width: the backdrop fills the screen, so a smaller or 16-bit decode shows.
        int aw = full ? u(960) : u(ART_W), ah = full ? u(540) : u(HERO_H);
        String alt = heroItem != null && url.equals(heroItem.backdrop) ? M3Images.sized(heroItem.backdropAlt, aw) : null;
        M3Images.loadFull(M3Images.sized(url, aw), alt, aw, ah, b -> {
            if (url.equals(backdropUrl)) compose(b, seeds);
        });
        prefetchNeighbours(aw);
    }

    /**
     * Downloads the artwork of the hero pages either side of this one into the HTTP cache, so turning the page
     * (by hand or every few seconds) needn't wait for the network before the picture and its title can show.
     */
    private void prefetchNeighbours(int aw) {
        Row r = pinnedHero() ? continueRow : heroRow;
        if (r == null || r.items == null || M3Data.isApp(r.kind) || r.items.size() < 2) return;
        int n = r.items.size(), at = r.items.indexOf(heroItem);
        if (at < 0) return;
        for (int d : new int[]{1, -1}) {
            Item it = r.items.get(((at + d) % n + n) % n);
            String art = it.backdrop != null ? it.backdrop : it.wide;
            if (art != null && art.startsWith("http")) M3Images.prefetch(M3Images.sized(art, aw));
            if (logosOn) M3Images.heroLogo(it.logo, u(LOGO_W), u(LOGO_H), b -> { });
        }
    }

    /** Hue from the artwork (off the main thread), re-seed the scheme, then bake and cross-fade the background. */
    private void compose(Bitmap art) { compose(art, true); }

    private void compose(Bitmap art, boolean seeds) {
        int gen = ++bgGen;
        String forUrl = composedUrl;
        M3Work.run(M3Work.HERO, () -> {
            if (gen != bgGen) return;                 // paged on already
            float h = art == null ? -1 : M3Style.hueOf(art);
            main.post(() -> {
                if (gen != bgGen) return;
                // The new scheme's colours are worked out now, for the picture; the screen takes them on with it.
                if (seeds && !fixedAccent && h >= 0 && Math.abs(((h - M3Style.seedHue + 540) % 360) - 180) >= 12) {
                    M3Style.seed(h);
                    paletteDirty = true;
                }
                int surface = M3Style.surface, card = M3Style.surfaceContainer;
                M3Work.run(M3Work.HERO, () -> {
                    if (gen != bgGen) return;
                    Bitmap baked = full ? bakeFull(art, surface) : bake(art, card, surface);
                    Runnable show = () -> {
                        if (gen != bgGen) return;
                        // Colours, picture and title change together.
                        if (paletteDirty) {
                            paletteDirty = false;
                            applyPalette();
                            rowsAdapter.repaint();
                        }
                        windowColor.setColor(surface);
                        setHeroColor(card);
                        showBackground(baked);
                        flushHeroText(forUrl);        // the title that waited for this picture, with it
                    };
                    main.post(() -> {
                        if (gen != bgGen) return;
                        if (logoReady) { show.run(); return; }
                        Runnable text = onLogo;       // a title that needed no new picture
                        artWaits = true;
                        onLogo = () -> { show.run(); if (text != null) text.run(); };
                    });
                });
            });
        });
    }

    /**
     * Eases the card to a new colour over the artwork's cross-fade. The artwork fades out to see-through on its
     * left, so it never carries the old card colour: the card shows through it, whatever colour it is right now.
     */
    private void setHeroColor(int color) {
        if (color == heroColor && heroColorAnim != null) return;
        int from = heroColor;
        heroColor = color;
        if (heroColorAnim != null) heroColorAnim.cancel();
        if (from == 0) { heroBg.setColor(color); heroColorAnim = android.animation.ValueAnimator.ofInt(0); return; }
        heroColorAnim = android.animation.ValueAnimator.ofArgb(from, color);
        heroColorAnim.setDuration(420);
        heroColorAnim.addUpdateListener(a -> heroBg.setColor((int) a.getAnimatedValue()));
        heroColorAnim.start();
    }

    /**
     * Full-bleed backdrop: the artwork filling the screen (laid out at 960x540 units, drawn at screen pixels), faded to
     * the window colour on the left behind the hero text, at the bottom behind the rows, and lightly at the top
     * behind the top bar. One opaque picture, like bake().
     */
    private static Bitmap bakeFull(Bitmap art, int window) {
        int w = 960, h = 540;                         // laid out for the whole screen, kept down to FULL_H
        Bitmap out = Bitmap.createBitmap(Math.round(w * K), Math.round(FULL_H * K), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.scale(K, K);
        c.drawColor(window);
        if (art == null) return out;
        float sw = art.getWidth(), sh = art.getHeight(), s = Math.max(w / sw, h / sh);
        float cw = w / s, ch = h / s;
        android.graphics.Rect src = new android.graphics.Rect(Math.round((sw - cw) / 2), Math.round((sh - ch) / 3),
                Math.round((sw + cw) / 2), Math.round((sh - ch) / 3 + ch));
        c.drawBitmap(art, src, new android.graphics.RectF(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        Paint g = new Paint();
        android.graphics.Shader.TileMode clamp = android.graphics.Shader.TileMode.CLAMP;
        // Dark behind the whole logo and text (they end at about .36), then a smootherstep out to nothing: bright
        // show artwork stays clear of them, with no edge where the shade stops.
        int n = 16;
        int[] cols = new int[n + 1];
        float[] pos = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            cols[i] = M3Style.withAlpha(window, .95f * (1 - t * t * t * (t * (t * 6 - 15) + 10)));
            pos[i] = .18f + t * .56f;
        }
        g.setDither(true);
        g.setShader(new android.graphics.LinearGradient(0, 0, w, 0, cols, pos, clamp));
        c.drawRect(0, 0, w, h, g);
        g.setShader(new android.graphics.LinearGradient(0, h * .4f, 0, FULL_H, Color.TRANSPARENT, window, clamp));
        c.drawRect(0, h * .4f, w, h, g);
        g.setShader(new android.graphics.LinearGradient(0, 0, 0, h * .2f, M3Style.withAlpha(window, .6f), Color.TRANSPARENT, clamp));
        c.drawRect(0, 0, w, h * .2f, g);
        return out;
    }

    /**
     * The hero's artwork area: the artwork cropped to fill it, rounded on the right like the card, and faded to
     * see-through on its left edge, so the card (and its colour of the moment) shows through it. One picture, so
     * the GPU draws no scrims or clips at run time.
     */
    private static Bitmap bake(Bitmap art, int card, int window) {
        int w = 960, h = Math.round(960f * HERO_H / ART_W);
        float rad = 28f * w / ART_W;
        Bitmap out = Bitmap.createBitmap(Math.round(w * K), Math.round(h * K), Bitmap.Config.ARGB_8888);
        if (art == null) return out;                  // see-through: the plain card
        Canvas c = new Canvas(out);
        c.scale(K, K);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(new android.graphics.RectF(0, 0, w, h), new float[]{0, 0, rad, rad, rad, rad, 0, 0},
                android.graphics.Path.Direction.CW);
        c.clipPath(clip);
        float sw = art.getWidth(), sh = art.getHeight(), s = Math.max(w / sw, h / sh);
        float cw = w / s, ch = h / s;
        android.graphics.Rect src = new android.graphics.Rect(Math.round((sw - cw) / 2), Math.round((sh - ch) / 3),
                Math.round((sw + cw) / 2), Math.round((sh - ch) / 3 + ch));
        c.drawBitmap(art, src, new android.graphics.RectF(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        Paint g = new Paint();
        android.graphics.Shader.TileMode clamp = android.graphics.Shader.TileMode.CLAMP;
        // Keeps the page dots readable: a shade that doesn't depend on the card colour.
        g.setShader(new android.graphics.LinearGradient(0, h * .7f, 0, h, Color.TRANSPARENT,
                Color.argb(110, 0, 0, 0), clamp));
        c.drawRect(0, h * .7f, w, h, g);
        // Fade the art out to nothing on the left along a smootherstep curve: level at both ends, no edge or knee.
        int n = 16;
        int[] cols = new int[n + 1];
        float[] pos = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            cols[i] = Color.argb(Math.round(255 * t * t * t * (t * (t * 6 - 15) + 10)), 0, 0, 0);
            pos[i] = t * .68f;
        }
        g.setShader(new android.graphics.LinearGradient(0, 0, w, 0, cols, pos, clamp));
        g.setDither(true);
        g.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
        c.drawRect(0, 0, w, h, g);
        return out;
    }

    private void showBackground(Bitmap baked) {
        View bg = full ? fullBg : this.bg;
        M3Motion.Dissolve next = new M3Motion.Dissolve(baked, bg.getBackground(), !full, u(28));
        bg.setBackground(next);
        next.start();
    }

    /** OK on a card or Play: in-launcher actions first, else the item's intent. */
    private void open(Item it, Intent i) {
        if ("apps".equals(it.action)) { selectTab(APPS_TAB, true); tabViews.get(APPS_TAB).requestFocus(); return; }
        if ("genre".equals(it.action)) { openGenre(it); return; }
        if (i != null) launch(i);
    }

    private void launch(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Search and the mic open the TV's assistant (Google TV: katniss) through Android, as the remote's mic does.
     * Started as an activity, katniss turns away any caller but the stock home ("Untrusted caller") and nothing
     * shows; showAssist() is delivered by the system. keyboard: Android's hint to start with typing, not voice.
     */
    private void assist(boolean keyboard) {
        Bundle args = new Bundle();
        if (keyboard) args.putBoolean(Intent.EXTRA_ASSIST_INPUT_HINT_KEYBOARD, true);
        if (showAssist(args)) return;
        launchAny(new Intent(keyboard ? "android.search.action.GLOBAL_SEARCH" : Intent.ACTION_ASSIST)
                .putExtra(Intent.EXTRA_ASSIST_INPUT_HINT_KEYBOARD, keyboard));
    }

    private void launchAny(Intent... options) {
        for (Intent i : options) {
            if (i.resolveActivity(getPackageManager()) != null) { launch(i); return; }
        }
        Toast.makeText(this, "Not available on this TV", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ views

    /** Animates a corner radius with the expressive overshoot. */
    private static ValueAnimator morph(ValueAnimator running, float from, float to, ValueAnimator.AnimatorUpdateListener l) {
        if (running != null) running.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(380);
        a.setInterpolator(new OvershootInterpolator(2.2f));
        a.addUpdateListener(l);
        a.start();
        return a;
    }

    /** A pill tab: selected = secondary container, focused = inverse with a spring. Focusing a tab switches to it. */
    private final class TabView extends TextView {
        final int index;
        private final Runnable switchTo;
        private final android.text.TextPaint wide = new android.text.TextPaint();

        TabView(Context c, int index) {
            super(c);
            this.index = index;
            switchTo = () -> { if (tab != index || genre != null) selectTab(index, true); };
            setText(TABS[index]);
            setTextSize(TypedValue.COMPLEX_UNIT_PX, u(14));
            setGravity(Gravity.CENTER);
            setIncludeFontPadding(false);
            setPadding(u(15), 0, u(15), 0);
            setFocusable(true);
            setOnFocusChangeListener((v, has) -> {
                paint();
                M3Style.springScale(this, has ? 1.06f : 1f);
                main.removeCallbacks(switchTo);
                if (has) main.postDelayed(switchTo, 240);
                if (has && rowsRv.computeVerticalScrollOffset() != 0) { focusedRow = -1; snapTo(0); }
            });
            setOnClickListener(v -> selectTab(index, true));
            paint();
        }

        /** Moves the highlight here if this is its tab, and takes on the colours. */
        void paint() {
            boolean sel = index == tab, foc = isFocused();
            if (foc || sel && !(getCurrentFocus() instanceof TabView)) tabBar.moveTo(this, foc);
            tint();
        }

        /** The text's colour, by how much of the highlight is behind it. */
        void tint() {
            float in = tabBar.cover(this);
            int on = androidx.core.graphics.ColorUtils.blendARGB(M3Style.onSecondaryContainer, M3Style.surface, tabBar.focus());
            setTextColor(androidx.core.graphics.ColorUtils.blendARGB(M3Style.withAlpha(M3Style.onSurface, .92f), on, in));
            setTypeface(M3Style.flex(in > .5f ? 780 : 640, 100));
        }

        /** As wide as its bolder, highlighted self, so nothing shifts when the highlight arrives. */
        @Override protected void onMeasure(int w, int h) {
            setMinWidth(0);
            wide.set(getPaint());
            wide.setTypeface(M3Style.flex(780, 100));
            setMinWidth((int) Math.ceil(wide.measureText(getText().toString())) + getPaddingLeft() + getPaddingRight());
            super.onMeasure(w, h);
        }
    }

    /**
     * A round tonal icon button (search, mic, settings, trailer). Focus: it grows, morphs to a rounded square,
     * takes the primary colour and gets an outline ring, as in the mockup.
     */
    private final class IconButton extends ImageView {
        private final GradientDrawable shape = new GradientDrawable();
        private final M3Style.Ring ring = new M3Style.Ring(u(3));
        private float radius = -1;
        private ValueAnimator anim;

        private int icRes;

        void setIcon(int res) {
            if (res == icRes) return;
            icRes = res;
            setImageDrawable(icon(res));
        }

        private boolean badge;
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** A small dot at the top right, as Material badges an icon. */
        void setBadge(boolean on) {
            if (badge == on) return;
            badge = on;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (!badge) return;
            float x = getWidth() * .84f, y = getHeight() * .16f;
            dot.setColor(M3Style.surface);                // a gap round it, so it reads on any colour
            c.drawCircle(x, y, u(6), dot);
            dot.setColor(M3Style.tertiary);
            c.drawCircle(x, y, u(4.5f), dot);
        }

        IconButton(Context c, int icon) {
            super(c);
            setIcon(icon);
            setScaleType(ScaleType.FIT_CENTER);
            setFocusable(true);
            setBackground(shape);
            setForeground(ring);
            setOnFocusChangeListener((v, has) -> {
                M3Style.springScale(this, has ? 1.12f : 1f);
                paint();
                float full = getHeight() / 2f, to = has ? u(12) : full;
                anim = morph(anim, radius < 0 ? full : radius, to, a -> {
                    radius = (float) a.getAnimatedValue();
                    shape.setCornerRadius(radius);
                    ring.radius = radius;
                    ring.invalidateSelf();
                });
            });
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            int p = Math.round(h * .27f);
            setPadding(p, p, p, p);
            if (!isFocused()) { radius = h / 2f; shape.setCornerRadius(radius); ring.radius = radius; }
        }

        void paint() {
            boolean f = isFocused();
            shape.setColor(f ? M3Style.primary : M3Style.surfaceHigh);
            setImageTintList(ColorStateList.valueOf(f ? M3Style.onPrimary : M3Style.onSurface));
            ring.set(f, M3Style.onSurface, u(2));
        }
    }

    /**
     * A hero button: filled (primary) or tonal pill with an icon. Focus keeps its colours, grows it and adds an
     * outline ring; the filled one also squares up a little, as in the mockup.
     */
    private final class PillButton extends TextView {
        private final GradientDrawable shape = new GradientDrawable();
        private final M3Style.Ring ring = new M3Style.Ring(u(3));
        private final boolean filled;
        private Drawable ic;
        private int icRes;
        private float radius = -1;
        private ValueAnimator anim;

        PillButton(Context c, int icon, boolean filled) {
            super(c);
            this.filled = filled;
            setIcon(icon);
            setCompoundDrawablePadding(u(6));
            setTextSize(TypedValue.COMPLEX_UNIT_PX, u(12));
            setTypeface(M3Style.flex(720, 100));
            setGravity(Gravity.CENTER);
            setIncludeFontPadding(false);
            setPadding(u(filled ? 16 : 14), 0, u(filled ? 20 : 17), 0);
            setFocusable(true);
            setBackground(shape);
            setForeground(ring);
            setOnFocusChangeListener((v, has) -> {
                M3Style.springScale(this, has ? 1.08f : 1f);
                paint();
                float full = getHeight() / 2f, to = has && filled ? u(12) : full;
                anim = morph(anim, radius < 0 ? full : radius, to, a -> {
                    radius = (float) a.getAnimatedValue();
                    shape.setCornerRadius(radius);
                    ring.radius = radius;
                    ring.invalidateSelf();
                });
            });
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (!isFocused()) { radius = h / 2f; shape.setCornerRadius(radius); ring.radius = radius; }
        }

        void setIcon(int res) {
            if (res == icRes) return;
            icRes = res;
            ic = icon(res);
            if (ic != null) ic.setBounds(0, 0, u(14), u(14));
            setCompoundDrawablesRelative(ic, null, null, null);
            if (ic != null) ic.setTint(filled ? M3Style.onPrimary : M3Style.onSecondaryContainer);
        }

        void paint() {
            int bgc = filled ? M3Style.primary : M3Style.secondaryContainer;
            int fg = filled ? M3Style.onPrimary : M3Style.onSecondaryContainer;
            shape.setColor(bgc);
            setTextColor(fg);
            if (ic != null) ic.setTint(fg);
            ring.set(isFocused(), M3Style.onSurface, u(2));
        }
    }

    /**
     * One card. Landscape title cards and Continue watching are a picture over an info area in one rounded
     * tile; genres are an expressive shape filled with artwork; apps are landscape banners. Focus, as in the
     * mockup: spring scale, corners morph tighter, a shadow and a primary outline ring outside the tile (genres
     * rotate and deepen their lobes instead).
     */

    final class Card extends LinearLayout {
        final int kind;
        final float radius;
        final GradientDrawable tile = new GradientDrawable();
        final M3Style.Ring ring = new M3Style.Ring(u(3));
        final M3Style.RoundImage photo, strip;
        /** Apps: what shows their focus, in the icon's own colour. */
        private M3Motion.Glow glow;
        M3Style.ShapeImage shape;
        private M3Style.PolarShape allShape;
        private Drawable allIcon;
        final FrameLayout picture;
        private FrameLayout box;
        final ImageView appImage;
        final TextView title, meta, appLabel, badge;
        final WaveProgress wave;
        final M3Style.RoundOutline outline;
        private volatile String photoUrl;     // the image threads look too, to skip a card that moved on
        private float r;
        private ValueAnimator anim;
        Item item;
        Row row;


        Card(Context c, int kind) {
            super(c);
            this.kind = kind;
            setOrientation(VERTICAL);
            setFocusable(true);
            setClipChildren(false);
            boolean land = kind == M3Data.LAND || kind == M3Data.CONTINUE;
            radius = u(kind == M3Data.GENRE ? 0 : kind == M3Data.FEATURE ? 22 : land ? 14 : 12);
            r = radius;
            int[] s = cardSize(kind);
            outline = new M3Style.RoundOutline(radius);
            // Shapes the focus shadow; genre shapes cast none (a box shadow would show behind the lobes).
            setOutlineProvider(kind == M3Data.GENRE || kind == M3Data.CIRCLE ? null : outline);

            photo = new M3Style.RoundImage(radius);
            photo.squareBottom = land;
            strip = new M3Style.RoundImage(radius);
            strip.squareTop = true;
            shape = kind == M3Data.GENRE ? new M3Style.ShapeImage(9, .07f, M3Style.primaryContainer) : null;
            picture = new FrameLayout(c);
            appImage = new ImageView(c);
            appLabel = text(kind == M3Data.FEATURE ? 22 : 9.5f, kind == M3Data.FEATURE ? M3Style.flex(850, 120) : M3Style.flex(650, 100));
            title = text(kind == M3Data.GENRE ? 11 : 12, kind == M3Data.GENRE ? M3Style.flex(720, 110) : M3Style.flex(720, 100));
            meta = text(9, M3Style.flex(480, 100));
            badge = text(8.5f, M3Style.flex(720, 100));
            wave = new WaveProgress(c);

            if (land) {
                // The tile colour sits only behind the info strip: under the picture it would be painted for nothing.
                tileRadius(radius);
                picture.setBackground(photo);
                addView(picture, new LayoutParams(-1, Math.round(s[0] * 9f / 16f)));
                LinearLayout info = new LinearLayout(c);
                info.setOrientation(VERTICAL);
                info.setPadding(u(10), u(7), u(10), u(7));
                info.setBackground(strip);
                addView(info, new LayoutParams(-1, -1));
                title.setMaxLines(1);
                title.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(title);
                meta.setMaxLines(1);
                meta.setEllipsize(TextUtils.TruncateAt.END);
                LayoutParams mp = new LayoutParams(-1, -2);
                mp.topMargin = u(3);
                info.addView(meta, mp);
                if (kind == M3Data.CONTINUE) {
                    LayoutParams wp = new LayoutParams(-1, u(8));
                    wp.topMargin = u(5);
                    info.addView(wave, wp);
                    // Time left as a pill on the picture, as in the mockup.
                    badge.setPadding(u(7), u(3), u(7), u(3));
                    FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                    bp.setMargins(u(8), u(8), 0, 0);
                    picture.addView(badge, bp);
                }
            } else if (kind == M3Data.TITLE) {
                picture.setBackground(photo);             // artwork and logo, drawn once into one picture
                addView(picture, new LayoutParams(-1, -1));
            } else if (kind == M3Data.GENRE) {
                setGravity(Gravity.CENTER_HORIZONTAL);
                picture.setBackground(shape);
                addView(picture, new LayoutParams(s[0], s[0]));
                title.setGravity(Gravity.CENTER);
                LayoutParams tp = new LayoutParams(-1, -2);
                tp.topMargin = u(7);
                addView(title, tp);
            } else if (kind == M3Data.CIRCLE) {        // an app: its icon in a circle, its name under it
                setGravity(Gravity.CENTER_HORIZONTAL);
                tile.setCornerRadius(u(36));
                picture.setBackground(tile);
                picture.addView(appImage, new FrameLayout.LayoutParams(-1, -1));
                addView(picture, new LayoutParams(u(72), u(72)));
                title.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(9.5f));
                title.setGravity(Gravity.CENTER);
                title.setMaxLines(1);
                title.setEllipsize(TextUtils.TruncateAt.END);
                LayoutParams tp = new LayoutParams(-1, -2);
                tp.topMargin = u(8);
                addView(title, tp);
            } else {                                   // APP and FEATURE: a banner, clipped to the tile
                // The box is clipped, not the card: the card's focus ring is drawn outside it.
                box = new FrameLayout(c);
                box.setOutlineProvider(outline);
                box.setClipToOutline(true);
                setBackground(tile);                  // dropped in bind() when a banner covers it
                tile.setCornerRadius(radius);
                addView(box, new LayoutParams(-1, -1));
                box.addView(appImage, new FrameLayout.LayoutParams(-1, -1));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
                lp.setMargins(u(10), 0, u(10), u(kind == M3Data.FEATURE ? 14 : 8));
                appLabel.setMaxLines(1);
                appLabel.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(appLabel, lp);
            }
            ring.radius = kind == M3Data.CIRCLE ? u(36) : radius;
            if (M3Data.isApp(kind)) {
                boolean round = kind == M3Data.CIRCLE;
                glow = round ? new M3Motion.Glow(u(72), u(72), u(36), u(28)) : new M3Motion.Glow(s[0], s[1], u(12), u(28));
                glow.on(this);
                setWillNotDraw(false);                 // a circle has no background, and draw() would be skipped
            }
            if (kind == M3Data.CIRCLE) picture.setForeground(ring);
            else if (kind != M3Data.GENRE) setForeground(ring);

            setOnFocusChangeListener((v, has) -> {
                M3Style.springScale(this, has ? focusScale() : 1f);
                setTranslationZ(has && glow == null ? u(8) : has ? 1 : 0);   // a glow, not a shadow, but still in front
                paint(has);
                if (glow != null) glow.show(has);
                if (kind == M3Data.GENRE) {
                    float a0 = shape.amp, r0 = shape.rotation, base = SHAPES[shapeIndex()][1];
                    float a1 = has ? base * 1.7f : base, r1 = has ? 360f / SHAPES[shapeIndex()][0] / 2 : 0;
                    anim = morph(anim, 0, 1, a -> {
                        float t = (float) a.getAnimatedValue();
                        shape.set(a0 + (a1 - a0) * t, r0 + (r1 - r0) * t);
                    });
                } else if (!M3Data.isApp(kind)) {      // apps keep their shape: the glow and the size show the focus
                    float from = r, to = has ? radius * .55f : radius;
                    anim = morph(anim, from, to, a -> {
                        r = (float) a.getAnimatedValue();
                        outline.radius = r;
                        tileRadius(r);
                        ring.radius = r;
                        ring.invalidateSelf();
                        photo.setRadius(r);
                        invalidateOutline();
                        if (box != null) box.invalidateOutline();
                    });
                }
            });
            setOnClickListener(v -> { if (item != null) open(item, item.intent); });
            if (M3Data.isApp(kind)) setOnLongClickListener(v -> {
                if (item == null || moving != null) return false;
                if ("apps".equals(item.action) && onForYou()) { chooseApps(); return true; }   // the row's last tile
                if (item.action != null || item.subtitle == null) return false;
                showAppMenu(this);
                return true;
            });
        }

        /** The glow, behind everything else in the card. */
        @Override public void draw(Canvas c) {
            if (glow != null) {
                boolean round = kind == M3Data.CIRCLE;
                glow.setBounds(round ? picture.getLeft() : 0, 0, round ? picture.getRight() : getWidth(), round ? picture.getBottom() : getHeight());
                glow.draw(c);
            }
            super.draw(c);
        }

        @Override protected boolean verifyDrawable(@NonNull Drawable d) { return d == glow || super.verifyDrawable(d); }

        float focusScale() { return kind == M3Data.GENRE ? 1.12f : M3Data.isApp(kind) ? 1.1f : 1.07f; }

        private void tileRadius(float r) {
            // Rounded bottom, square top: a rounded rect plus a plain rect, not a path (paths are slow on the TV's GPU).
            if (kind == M3Data.LAND || kind == M3Data.CONTINUE) strip.setRadius(r);
            else tile.setCornerRadius(r);
        }

        private int shapeIndex() {
            int i = row == null || row.items == null ? 0 : row.items.indexOf(item);
            return Math.max(0, i) % SHAPES.length;
        }

        /** Colours for the current scheme and focus state. */
        void paint(boolean focused) {
            ring.set(focused && glow == null, M3Style.primary, u(2.5f));   // apps glow; a ring there means moving
            if (glow != null && (item == null || item.icon == null)) glow.setColor(M3Style.primary);
            boolean all = item != null && item.action != null;
            int tc = kind == M3Data.FEATURE || all ? M3Style.primaryContainer : M3Data.isApp(kind) ? M3Style.surfaceHighest : M3Style.surfaceHigh;
            if (allShape != null) {
                allShape.setColor(M3Style.primary);
                allIcon.setTint(M3Style.onPrimary);
            }
            tile.setColor(tc);
            strip.setFill(tc);
            title.setTextColor(focused && (kind == M3Data.GENRE || kind == M3Data.CIRCLE) ? M3Style.primary : M3Style.onSurface);
            meta.setTextColor(M3Style.onSurfaceVar);
            badge.setBackground(M3Style.round(M3Style.primary, 99));
            badge.setTextColor(M3Style.onPrimary);
            appLabel.setTextColor(kind == M3Data.FEATURE || all ? M3Style.onPrimaryContainer : M3Style.onSurface);
            photo.setFill(M3Style.surfaceHighest);
            if (shape != null) shape.setColor(focused ? M3Style.primary : M3Style.primaryContainer);
            wave.invalidate();
        }

        /** Off the screen, waiting to be another card: lets its picture go. */
        void unbind() {
            photoUrl = null;
            photo.setBitmap(null);
            if (shape != null) shape.setBitmap(null);
        }

        void bind(Item it, Row rw) {
            item = it;
            row = rw;
            setFocusable(it != null);
            paint(isFocused());
            if (it == null) {                          // skeleton while the row loads
                title.setText(null);
                meta.setText(null);
                badge.setVisibility(GONE);
                appLabel.setText(null);
                appImage.setImageDrawable(null);
                photoUrl = null;
                photo.setBitmap(null);
                if (shape != null) shape.setBitmap(null);
                wave.setVisibility(GONE);
                return;
            }
            title.setText(it.title);
            setContentDescription(it.title);
            if (glow != null) {
                glow.setColor(it.glow != 0 ? it.glow : M3Style.primary);
            }
            if (kind == M3Data.TITLE) {
                int w = getLayoutParams().width, h = getLayoutParams().height;
                String key = it.wide + "|" + it.logo + "|" + w;
                photoUrl = key;
                Bitmap ready = titleArt.get(key);
                photo.setBitmap(ready);
                if (ready == null) titleCard(it, w, h, key, () -> key.equals(photoUrl), b -> { if (key.equals(photoUrl)) photo.setBitmap(b); });
            } else if (kind == M3Data.LAND || kind == M3Data.CONTINUE) {
                if (kind == M3Data.CONTINUE) {
                    meta.setText(it.subtitle != null ? it.subtitle : it.cardTitle != null ? it.cardText : "Nuvio");
                    badge.setText(it.cardTitle == null ? it.meta : null);
                    badge.setVisibility(it.meta != null && it.cardTitle == null ? VISIBLE : GONE);
                } else {
                    meta.setText(it.cardTitle != null ? it.cardText : it.meta);
                }
                if (it.cardTitle != null) title.setText(it.cardTitle);     // its picture already has the title
                wave.setVisibility(it.progress > 0 ? VISIBLE : GONE);
                wave.progress = Math.max(0, it.progress);
                int pw = getLayoutParams().width, ph = Math.round(pw * 9f / 16f);
                if (it.channelLogo) {                  // a logo: fitted on its own tile, never cropped
                    String url = "logo|" + it.wide;
                    photoUrl = url;
                    photo.setBitmap(null);
                    M3Images.logo(it.wide, pw, ph, b -> { if (url.equals(photoUrl)) photo.setBitmap(b); });
                } else {
                    loadPicture(it.wide, pw, ph, photo::setBitmap);
                }
            } else if (kind == M3Data.GENRE) {
                float[] sh = SHAPES[shapeIndex()];
                M3Style.ShapeImage fresh = new M3Style.ShapeImage((int) sh[0], sh[1], M3Style.primaryContainer);
                // Each tile in the row gets its own shape: swap in a drawable with that lobe count.
                picture.setBackground(fresh);
                shape = fresh;
                int size = getLayoutParams().width;
                loadPicture(it.wide, size, size, b -> { if (shape == fresh) fresh.setBitmap(b); });
            } else if (kind == M3Data.CIRCLE) {
                appImage.setImageDrawable(it.icon != null ? it.icon : cookie(44));
                appImage.setImageTintList(null);
                appImage.setScaleType(it.icon != null ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER);
            } else {
                setBackground(it.icon != null && it.banner && kind != M3Data.FEATURE ? null : tile);
                if (it.icon != null) {
                    appImage.setImageDrawable(it.icon);
                    appImage.setImageTintList(null);
                    boolean banner = it.banner;
                    appImage.setScaleType(banner ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
                    int p = banner ? 0 : u(kind == M3Data.FEATURE ? 34 : 12);
                    appImage.setPadding(p, banner ? 0 : u(6), p, banner ? 0 : u(kind == M3Data.FEATURE ? 50 : 22));
                    appLabel.setText(banner ? null : it.title);     // a banner already names the app
                    appLabel.setGravity(Gravity.START);
                } else {                               // "All apps": a cookie on the tonal tile
                    appImage.setImageDrawable(cookie(32));
                    appImage.setImageTintList(null);
                    appImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    appImage.setPadding(0, u(9), 0, u(29));
                    android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(it.title);
                    if (it.meta != null) {
                        int at = sb.length();
                        sb.append("  ").append(it.meta.replace(" apps", ""));
                        sb.setSpan(new android.text.style.ForegroundColorSpan(M3Style.withAlpha(M3Style.onPrimaryContainer, .65f)),
                                at, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    appLabel.setText(sb);
                    appLabel.setGravity(Gravity.CENTER);
                }
                appLabel.setVisibility(appLabel.getText().length() == 0 ? GONE : VISIBLE);
            }
        }

        /** The cookie with the grid in it, for the tile that isn't an app. */
        private Drawable cookie(int size) {
            allShape = new M3Style.PolarShape(M3Style.primary, 9, .07f);
            allIcon = icon(R.drawable.m3_ic_apps);
            allIcon.setTint(M3Style.onPrimary);
            android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new Drawable[]{
                    allShape, new android.graphics.drawable.InsetDrawable(allIcon, u(size * .22f))});
            l.setLayerSize(0, u(size), u(size));
            l.setLayerSize(1, u(size), u(size));
            return l;
        }

        private void loadPicture(String src, int w, int h, java.util.function.Consumer<Bitmap> to) {
            String url = M3Images.sized(src, w);
            photoUrl = url;
            to.accept(null);
            if (url != null) M3Images.load(url, w, h, () -> url.equals(photoUrl), b -> { if (url.equals(photoUrl)) to.accept(b); });
        }
    }

    /** Page dots in the hero: where its title sits in its row, the current one a wide pill. */
    private static final class Dots extends View {
        private int index, count;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        Dots(Context c) { super(c); }

        void set(int i, int n) {
            index = Math.max(0, i);
            count = n;
            setVisibility(n > 1 ? VISIBLE : INVISIBLE);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            int shown = Math.min(count, 6), start = Math.max(0, Math.min(index - 2, count - shown));
            float h = getHeight(), gap = h * .7f, wide = h * 3.2f;
            float x = getWidth() - ((shown - 1) * (h + gap) + wide);
            for (int k = 0; k < shown; k++) {
                boolean on = start + k == index;
                float w = on ? wide : h;
                p.setColor(on ? M3Style.onSurface : M3Style.withAlpha(M3Style.onSurface, .4f));
                r.set(x, 0, x + w, h);
                c.drawRoundRect(r, h / 2, h / 2, p);
                x += w + gap;
            }
        }
    }

    /** The M3 Expressive wavy progress indicator: a sine wave up to the position, a flat track after it. */
    static final class WaveProgress extends View {
        float progress;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        WaveProgress(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), mid = h / 2f, end = Math.max(h, w * progress);
            p.setStrokeWidth(h * .42f);
            p.setColor(M3Style.withAlpha(M3Style.onSurfaceVar, .35f));
            if (end + h < w) c.drawLine(end + h, mid, w - h / 2, mid, p);
            p.setColor(M3Style.primary);
            path.reset();
            float wl = h * 3.2f;
            for (float x = h / 2; x <= end; x += 2) {
                float y = (float) (mid + Math.sin(x / wl * Math.PI * 2) * h * .25f);
                if (x == h / 2) path.moveTo(x, y); else path.lineTo(x, y);
            }
            c.drawPath(path, p);
        }
    }

    /**
     * Draws a title card once, off the main thread: the artwork cropped to fill, a dark fade at the bottom left,
     * and the title's logo there (or its name in display type when the catalog has no logo).
     */
    private void titleCard(Item it, int w, int h, String key, java.util.function.BooleanSupplier wanted,
                           java.util.function.Consumer<Bitmap> done) {
        int fill = M3Style.surfaceHigh;
        M3Images.loadOrNull(M3Images.sized(it.wide, w), w, h, wanted, art -> {
            String logo = it.logo == null ? null : it.logo.replaceFirst("/t/p/[a-z0-9]+/", "/t/p/w300/");
            M3Images.loadOrNull(logo, Math.round(w * .6f), Math.round(h * .4f), wanted, mark -> M3Work.run(M3Work.IMAGES, () -> {
                if (!wanted.getAsBoolean()) return;
                Bitmap out = drawTitleCard(art, mark, it.title, w, h, fill);
                main.post(() -> {
                    titleArt.put(key, out);
                    done.accept(out);
                });
            }));
        });
    }

    private static Bitmap drawTitleCard(Bitmap art, Bitmap logo, String title, int w, int h, int fill) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(fill);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        if (art != null) {
            float sw = art.getWidth(), sh = art.getHeight(), s = Math.max(w / sw, h / sh), cw = w / s, ch = h / s;
            c.drawBitmap(art, new android.graphics.Rect(Math.round((sw - cw) / 2), Math.round((sh - ch) / 2),
                    Math.round((sw + cw) / 2), Math.round((sh + ch) / 2)), new android.graphics.RectF(0, 0, w, h), p);
        }
        Paint g = new Paint();
        g.setShader(new android.graphics.LinearGradient(0, h, w * .35f, h * .25f, Color.argb(190, 0, 0, 0),
                Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, g);
        float pad = h * .09f;
        if (logo != null) {
            float s = Math.min(w * .56f / logo.getWidth(), h * .34f / logo.getHeight());
            float lw = logo.getWidth() * s, lh = logo.getHeight() * s;
            p.setShadowLayer(h * .05f, 0, 0, Color.argb(150, 0, 0, 0));
            c.drawBitmap(logo, null, new android.graphics.RectF(pad, h - pad - lh, pad + lw, h - pad), p);
        } else {
            android.text.TextPaint t = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            t.setTypeface(M3Style.flex(900, 118));
            t.setTextSize(h * .16f);
            t.setColor(Color.WHITE);
            t.setShadowLayer(h * .05f, 0, 0, Color.argb(150, 0, 0, 0));
            String name = title == null ? "" : title;
            int room = Math.round(w - 2 * pad);
            if (t.measureText(name) <= room) {
                c.drawText(name, pad, h - pad - t.descent(), t);
            } else {                              // long names (YouTube videos): two smaller lines, then "…"
                t.setTextSize(h * .115f);
                android.text.StaticLayout sl = android.text.StaticLayout.Builder.obtain(name, 0, name.length(), t, room)
                        .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, .92f).build();
                c.save();
                c.translate(pad, h - pad - sl.getHeight());
                sl.draw(c);
                c.restore();
            }
        }
        return out;
    }

    /** Between two banners on the Apps tab: half on each side of a card, taken off the row's own margin. */
    private static final int GRID_GAP = 12;

    /** Card sizes in canvas units: landscape tiles are a 16:9 picture plus the info area under it. */
    private int[] cardSize(int kind) {
        switch (kind) {
            case M3Data.CONTINUE: return new int[]{u(196), u(196 * 9 / 16f + 60)};
            case M3Data.LAND: return new int[]{u(160), u(160 * 9 / 16f + 44)};
            case M3Data.TITLE: return new int[]{u(184), u(184 * 9 / 16f)};
            case M3Data.APP: return new int[]{u(124), u(70)};
            case M3Data.GRID: return new int[]{u(134), u(76)};     // 6 cards and 5 gaps of 12: the page between its margins
            case M3Data.GENRE: return new int[]{u(84), u(84 + 20)};
            case M3Data.CIRCLE: return new int[]{u(84), u(72 + 24)};
            case M3Data.FEATURE: return new int[]{u(300), u(169)};
            default: return new int[]{u(156), u(124)};
        }
    }

    private final class CardsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        Row row;

        void setRow(Row r) { row = r; notifyDataSetChanged(); }

        @Override public int getItemViewType(int position) { return row.kind; }
        @Override public int getItemCount() { return row == null ? 0 : row.items == null ? 6 : row.items.size(); }

        @NonNull @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int kind) {
            Card c = new Card(parent.getContext(), kind);
            int[] s = cardSize(kind);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(s[0], s[1]);
            if (kind == M3Data.GRID) lp.leftMargin = lp.rightMargin = u(GRID_GAP / 2);
            else lp.rightMargin = u(kind == M3Data.GENRE || kind == M3Data.CIRCLE ? 16 : 14);
            c.setLayoutParams(lp);
            return new RecyclerView.ViewHolder(c) {};
        }

        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int pos) {
            ((Card) h.itemView).bind(row.items == null ? null : row.items.get(pos), row);
        }

        @Override public void onViewRecycled(@NonNull RecyclerView.ViewHolder h) { ((Card) h.itemView).unbind(); }
    }

    /**
     * Up/Down between rows lands on the card in the same column, measured inside the rows (which share their
     * padding), not on screen: mid-scroll the screen positions move, and the nearest card there zigzags.
     */
    private View sameColumn(RecyclerView cards, View focused, int d) {
        View card = focused;
        while (card != null && card.getParent() != cards)
            card = card.getParent() instanceof View ? (View) card.getParent() : null;
        RecyclerView.ViewHolder here = card == null ? null : rowsRv.findContainingViewHolder(cards);
        if (here == null) return null;
        int r = here.getLayoutPosition() + d;
        if (r < 0) return null;                       // up from the first row: hero buttons or tabs, as before
        RecyclerView.ViewHolder there = rowsRv.findViewHolderForLayoutPosition(r);
        if (!(there instanceof RowsAdapter.Holder)) return null;
        RecyclerView next = ((RowsAdapter.Holder) there).cards;
        int x = card.getLeft() + card.getWidth() / 2;
        View best = null;
        int bestD = Integer.MAX_VALUE;
        for (int i = 0; i < next.getChildCount(); i++) {
            View c = next.getChildAt(i);
            if (!c.isFocusable() || c.getVisibility() != View.VISIBLE) continue;
            int cx = c.getLeft() + c.getWidth() / 2;
            if (cx < 0 || c.getLeft() > next.getWidth()) continue;   // laid out off the row's visible span
            int dd = Math.abs(cx - x);
            if (dd < bestD) { bestD = dd; best = c; }
        }
        return best;
    }

    private final class RowsAdapter extends RecyclerView.Adapter<RowsAdapter.Holder> {
        final class Holder extends RecyclerView.ViewHolder {
            final TextView title, note;
            final RecyclerView cards;
            final CardsAdapter adapter = new CardsAdapter();

            Holder(LinearLayout v, TextView title, TextView note, RecyclerView cards) {
                super(v);
                this.title = title;
                this.note = note;
                this.cards = cards;
                cards.setAdapter(adapter);
            }
        }

        /** New colours for every visible card without rebinding (and reloading) them. */
        void repaint() {
            for (int i = 0; i < rowsRv.getChildCount(); i++) {
                View rowView = rowsRv.getChildAt(i);
                RecyclerView.ViewHolder h = rowsRv.getChildViewHolder(rowView);
                if (!(h instanceof Holder)) continue;
                ((Holder) h).title.setTextColor(M3Style.onSurface);
                ((Holder) h).note.setTextColor(M3Style.onSurfaceVar);
                RecyclerView cards = ((Holder) h).cards;
                for (int j = 0; j < cards.getChildCount(); j++)
                    if (cards.getChildAt(j) instanceof Card) ((Card) cards.getChildAt(j)).paint(cards.getChildAt(j).isFocused());
            }
        }

        @Override public int getItemCount() { return rows.size(); }

        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout v = new LinearLayout(parent.getContext());
            v.setOrientation(LinearLayout.VERTICAL);
            v.setClipChildren(false);
            v.setClipToPadding(false);
            v.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            // Header: title in wide bold type, then a small note (the source), on one baseline.
            LinearLayout head = new LinearLayout(parent.getContext());
            head.setBaselineAligned(true);
            head.setPadding(u(48), u(4), u(48), 0);
            TextView t = text(16, M3Style.flex(760, 112));
            head.addView(t);
            TextView n = text(10, M3Style.flex(500, 100));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
            np.leftMargin = u(8);
            head.addView(n, np);
            v.addView(head);
            // Left and Right never leave a row: at its first or last card the focus stays put. RecyclerView's own
            // search runs first, so a card not laid out yet is still scrolled to.
            RecyclerView cards = new RecyclerView(parent.getContext()) {
                @Override public View focusSearch(View focused, int direction) {
                    if (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) {
                        View same = sameColumn(this, focused, direction == View.FOCUS_DOWN ? 1 : -1);
                        if (same != null) return same;
                    }
                    View next = super.focusSearch(focused, direction);
                    if (direction != View.FOCUS_LEFT && direction != View.FOCUS_RIGHT) return next;
                    if (next == null) return focused;
                    for (View p = next; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null)
                        if (p == this) return next;
                    return focused;
                }
            };
            cards.setLayoutManager(new LinearLayoutManager(parent.getContext(), LinearLayoutManager.HORIZONTAL, false));
            cards.setRecycledViewPool(pool);
            cards.setItemAnimator(null);
            cards.setHasFixedSize(true);
            cards.setClipChildren(false);
            cards.setClipToPadding(false);
            cards.setPadding(u(48), u(10), u(48), u(18));
            v.addView(cards, new LinearLayout.LayoutParams(-1, -2));
            return new Holder(v, t, n, cards);
        }

        @Override public void onBindViewHolder(@NonNull Holder h, int pos) {
            Row r = rows.get(pos);
            h.title.setText(r.title);
            h.title.setTextColor(M3Style.onSurface);
            ((View) h.title.getParent()).setVisibility(r.title.isEmpty() ? View.GONE : View.VISIBLE);
            h.note.setText(r.note);
            h.note.setTextColor(M3Style.onSurfaceVar);
            h.note.setVisibility(r.note == null ? View.GONE : View.VISIBLE);
            int side = u(r.kind == M3Data.GRID ? 48 - GRID_GAP / 2 : 48);
            h.cards.setPadding(side, h.cards.getPaddingTop(), side, h.cards.getPaddingBottom());
            if (h.adapter.row != r) {
                h.adapter.setRow(r);
                h.cards.scrollToPosition(0);
            } else {
                h.adapter.notifyDataSetChanged();
            }
        }
    }
}
