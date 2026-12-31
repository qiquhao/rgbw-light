package com.qiquhao.rgbwlight;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity implements BleLight.Listener {

    private static final int REQ_PERM = 100;
    private static final int REQ_BT = 101;

    private static final int C_BG = 0xFFFFFFFF;
    private static final int C_BLUE = 0xFF2E7CF0;
    private static final int C_TEXT = 0xFF1F2329;
    private static final int C_GRAY = 0xFF6B7280;
    private static final int C_HINT = 0xFF9AA0A6;
    private static final int C_LINE = 0xFFECEFF3;
    private static final int C_PAGE_BG = 0xFFF5F6F8;

    // 情景预设（RGBW）
    private static final String[] PRESET_NAMES = {"海水", "溪流", "黄昏", "雷龙", "七彩", "鹦鹉", "红草", "绿草", "金鱼", "红龙", "锦鲤"};
    private static final int[] PRESET_MODES = {12, 11, 10, 9, 8, 7, 6, 5, 4, 2, 3};
    private static final int[][] PRESET_ATTRS = {
            {5, 5, 100, 100}, {100, 100, 100, 100}, {100, 24, 0, 100}, {85, 63, 37, 100},
            {78, 59, 39, 100}, {100, 53, 44, 100}, {89, 67, 64, 100}, {60, 81, 74, 100},
            {72, 42, 74, 100}, {100, 57, 65, 100}, {100, 45, 100, 100}
    };
    private static final int[] PRESET_IMGS = {
            R.drawable.scene_1, R.drawable.scene_2, R.drawable.scene_3, R.drawable.scene_4,
            R.drawable.scene_5, R.drawable.scene_6, R.drawable.scene_7, R.drawable.scene_8,
            R.drawable.scene_9, R.drawable.scene_10, R.drawable.scene_11
    };

    private static final String[] SWATCH_NAMES = {"红", "绿", "蓝", "白", "黄", "品红"};
    private static final int[][] SWATCH_RGBW = {
            {100, 0, 0, 0}, {0, 100, 0, 0}, {0, 0, 100, 0},
            {0, 0, 0, 100}, {100, 100, 0, 0}, {100, 0, 100, 0}
    };
    private static final String[] LOOP_NAMES = {"执行一次", "每天", "周一至周五", "周末"};
    private static final int[][] LOOP_CYCLE = {
            {0, 0, 0, 0, 0, 0, 0},
            {1, 1, 1, 1, 1, 1, 1},
            {1, 1, 1, 1, 1, 0, 0},
            {0, 0, 0, 0, 0, 1, 1}
    };

    private BleLight ble;
    private SharedPreferences prefs;

    private TextView titleText;
    private TextView btnScan;
    private TextView scanEmpty;
    private ScrollView scanScroll;
    private LinearLayout deviceList;
    private LinearLayout devicePage;
    private FrameLayout pagesContainer;
    private final View[] pages = new View[4];
    private final TabIconView[] tabIcons = new TabIconView[4];
    private final TextView[] tabLabels = new TextView[4];
    private final int[] tabIconTypes = {TabIconView.PALETTE, TabIconView.SCENE, TabIconView.SIMPLE_TIMER, TabIconView.TIMER};
    private final String[] tabNames = {"色彩", "情景", "简易定时", "定时"};
    private int currentTab = 0;

    private boolean connected = false;
    private boolean powerOn = false;
    private boolean powerKnown = false;
    private int haveColour = 4;
    private int deviceType = 4;
    private int mode = 19;
    private int remark2 = 2;
    private final int[] values = new int[]{50, 50, 50, 50, 50};
    private final Map<String, Object> lastState = new LinkedHashMap<String, Object>();
    private final Map<String, Object> pendingVals = new HashMap<String, Object>();
    private final Map<String, Long> pendingExp = new HashMap<String, Long>();

    // 色彩页
    private ColorWheelView wheel;
    private TextView powerBtn;
    private SeekBar brightBar;
    private TextView brightVal;
    private final SeekBar[] chBars = new SeekBar[4];
    private final TextView[] chVals = new TextView[4];
    private final int[] brightBase = new int[]{50, 50, 50, 50};
    private int brightPct = 100;
    private boolean brightDragging = false;
    private final boolean[] chDragging = new boolean[4];
    private final TextView[] customSlots = new TextView[6];
    private final TextView[] fixedSwatches = new TextView[6];
    private final List<int[]> customColors = new ArrayList<int[]>();

    // 情景页
    private LinearLayout sceneGrid;
    private final List<View> sceneCells = new ArrayList<View>();
    private final List<int[]> customScenes = new ArrayList<int[]>();

    // 简易定时页
    private int stOn = -1;
    private int stOff = -1;
    private int stLoop = 0;
    private TextView stOnVal, stOffVal, stLoopVal, stBtn, stStatus;

    // 定时页
    private final List<int[]> nodes = new ArrayList<int[]>(); // {time, r, g, b, w}
    private final int[] week = {1, 1, 1, 1, 1, 1, 1};
    private int timerMethod = 2;
    private boolean timerDirty = false;
    private LinearLayout nodeListBox;
    private final TextView[] weekViews = new TextView[7];
    private TextView methodGrad, methodJump;

    private boolean updateChecking = false;
    private long downloadId = -1;
    private boolean receiverRegistered = false;
    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (downloadId < 0 || id != downloadId) return;
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) return;
            DownloadManager.Query q = new DownloadManager.Query();
            q.setFilterById(id);
            android.database.Cursor c = null;
            try {
                c = dm.query(q);
                if (c != null && c.moveToFirst()) {
                    int st = c.getInt(c.getColumnIndex(DownloadManager.COLUMN_STATUS));
                    if (st == DownloadManager.STATUS_SUCCESSFUL) {
                        Uri uri = dm.getUriForDownloadedFile(id);
                        showBubble("下载完成，正在安装");
                        installApk(uri);
                    } else {
                        showBubble("下载失败，请稍后重试");
                    }
                }
            } catch (Exception e) {
                showBubble("下载失败，请稍后重试");
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
        }
    };

    private TextView bubble;
    private final Runnable hideBubble = new Runnable() {
        @Override public void run() {
            if (bubble != null) bubble.setVisibility(View.GONE);
        }
    };

    private final Runnable pendingSync = new Runnable() {
        @Override public void run() {
            pendingVals.clear();
            pendingExp.clear();
            if (connected) ble.requestStatus();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(C_BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        prefs = getSharedPreferences("rgbw", MODE_PRIVATE);
        loadPrefs();
        ble = new BleLight(this, this);
        setContentView(buildUi());
        applyValuesToUi();

        try {
            IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(downloadReceiver, f, Context.RECEIVER_EXPORTED);
            else registerReceiver(downloadReceiver, f);
            receiverRegistered = true;
        } catch (Exception ignored) {}
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() { checkUpdate(false); }
        }, 1200);
        if (!checkAndRequestPermissions()) return;
        ensureBluetoothAndScan();
    }

    // ---------------- 基础工具 ----------------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int fill, int strokeColor, int strokeWidth, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (strokeWidth > 0) g.setStroke(dp(strokeWidth), strokeColor);
        return g;
    }

    private TextView tv(String s, int color, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return t;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(C_LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    // ---------------- 界面骨架 ----------------

    private Drawable rippleBg(Drawable content, int rippleColor) {
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rippleColor), content, null);
    }

    private GradientDrawable card(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView button(String text, boolean primary) {
        TextView b = tv(text, primary ? 0xFFFFFFFF : C_BLUE, 15);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        Drawable bg = primary ? shape(C_BLUE, C_BLUE, 0, 12) : shape(C_BG, 0xFFDCE3EE, 1, 12);
        b.setBackground(rippleBg(bg, primary ? 0x55FFFFFF : 0x222E7CF0));
        b.setClickable(true);
        return b;
    }

    private void setSeekTint(SeekBar bar, int color) {
        android.content.res.ColorStateList c = android.content.res.ColorStateList.valueOf(color);
        bar.setProgressTintList(c);
        bar.setThumbTintList(c);
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE8ECF1));
    }

    private TextView sectionTitle(String text) {
        TextView t = tv(text, C_HINT, 12);
        t.setPadding(dp(4), dp(8), 0, dp(6));
        return t;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        LinearLayout header = row();
        header.setPadding(dp(16), 0, dp(12), 0);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        TextView logo = tv("灯", 0xFFFFFFFF, 13);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(C_BLUE, C_BLUE, 0, 8));
        header.addView(logo, new LinearLayout.LayoutParams(dp(28), dp(28)));

        titleText = tv("水族灯", C_TEXT, 18);
        titleText.setTypeface(Typeface.DEFAULT_BOLD);
        titleText.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { checkUpdate(true); return true; }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        header.addView(titleText, tlp);

        btnScan = tv("扫描", C_BLUE, 14);
        btnScan.setTypeface(Typeface.DEFAULT_BOLD);
        btnScan.setGravity(Gravity.CENTER);
        btnScan.setPadding(dp(16), 0, dp(16), 0);
        btnScan.setBackground(rippleBg(shape(0xFFEAF1FE, 0xFFEAF1FE, 0, 17), 0x332E7CF0));
        btnScan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (connected) {
                    ble.disconnect();
                } else if (ble.isScanning()) {
                    ble.stopScan();
                } else {
                    if (checkAndRequestPermissions()) ensureBluetoothAndScan();
                }
            }
        });
        header.addView(btnScan, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));
        root.addView(header);

        View topLine = new View(this);
        topLine.setBackgroundColor(C_LINE);
        root.addView(topLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content);

        // 扫描页
        scanScroll = new ScrollView(this);
        scanScroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scanScroll.setBackgroundColor(C_PAGE_BG);
        LinearLayout scanBox = column();
        scanBox.setPadding(dp(12), dp(10), dp(12), dp(16));
        TextView hint = tv("打开水族灯电源，靠近手机即可自动发现", C_HINT, 12);
        hint.setPadding(dp(6), dp(2), dp(6), dp(10));
        scanBox.addView(hint);
        deviceList = column();
        scanBox.addView(deviceList);
        scanEmpty = tv("未发现设备\n确认灯已通电，且没有被其他手机连接", C_HINT, 13);
        scanEmpty.setGravity(Gravity.CENTER);
        scanEmpty.setPadding(0, dp(70), 0, dp(20));
        scanEmpty.setVisibility(View.GONE);
        scanBox.addView(scanEmpty);
        TextView checkBtn = tv("检查更新", C_BLUE, 13);
        checkBtn.setGravity(Gravity.CENTER);
        checkBtn.setPadding(0, dp(22), 0, dp(10));
        checkBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkUpdate(true); }
        });
        scanBox.addView(checkBtn);
        scanScroll.addView(scanBox);
        content.addView(scanScroll);

        // 设备页
        devicePage = column();
        devicePage.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        devicePage.setBackgroundColor(C_PAGE_BG);
        devicePage.setVisibility(View.GONE);
        content.addView(devicePage);

        pagesContainer = new FrameLayout(this);
        pagesContainer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        devicePage.addView(pagesContainer);

        pages[0] = buildColorPage();
        pages[1] = buildScenePage();
        pages[2] = buildSimpleTimerPage();
        pages[3] = buildTimerPage();
        for (int i = 0; i < 4; i++) {
            pages[i].setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pages[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
            pagesContainer.addView(pages[i]);
        }

        // 底部导航
        View navLine = new View(this);
        navLine.setBackgroundColor(C_LINE);
        devicePage.addView(navLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        LinearLayout nav = row();
        nav.setBackgroundColor(C_BG);
        nav.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));
        devicePage.addView(nav);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = column();
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(6), 0, dp(4));
            TabIconView icon = new TabIconView(this);
            icon.setType(tabIconTypes[i]);
            item.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView label = tv(tabNames[i], C_HINT, 11);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(4), 0, 0);
            item.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(idx); }
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            tabIcons[i] = icon;
            tabLabels[i] = label;
        }
        switchTab(0);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bubble = new TextView(this);
        bubble.setTextColor(0xFFFFFFFF);
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        bubble.setGravity(Gravity.CENTER);
        bubble.setPadding(dp(20), dp(11), dp(20), dp(11));
        bubble.setBackground(shape(0xE61F2329, 0x00000000, 0, 22));
        bubble.setElevation(dp(6));
        bubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        blp.bottomMargin = dp(92);
        wrapper.addView(bubble, blp);
        return wrapper;
    }

    private void showBubble(String msg) {
        if (bubble == null) return;
        bubble.setText(msg);
        bubble.setVisibility(View.VISIBLE);
        bubble.setAlpha(0f);
        bubble.animate().alpha(1f).setDuration(120).start();
        mainHandler.removeCallbacks(hideBubble);
        mainHandler.postDelayed(hideBubble, 2000);
    }

    private void applyBrightness(int pct) {
        if (pct < 1) pct = 1;
        if (pct > 100) pct = 100;
        brightPct = pct;
        for (int i = 0; i < 4; i++) {
            int v = Math.round(brightBase[i] * pct / 100f);
            if (v < 1 && brightBase[i] > 0) v = 1;
            values[i] = v;
        }
        updateChannelUiFromValues();
    }

    private void setBaseFromValues() {
        for (int i = 0; i < 4; i++) brightBase[i] = values[i];
        brightPct = 100;
        if (brightBar != null) {
            if (brightBar.getProgress() != 99) brightBar.setProgress(99);
            brightVal.setText("100");
        }
        saveBrightState();
    }

    private void saveBrightState() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            sb.append(brightBase[i]);
        }
        prefs.edit().putInt("bright_pct", brightPct).putString("bright_base", sb.toString()).apply();
    }

    private void syncBrightUi() {
        if (brightBar == null) return;
        int p = Math.max(1, Math.min(100, brightPct));
        if (brightBar.getProgress() != p - 1) brightBar.setProgress(p - 1);
        brightVal.setText(String.valueOf(p));
    }

    private int[] expectedBrightValues() {
        int[] e = new int[4];
        for (int i = 0; i < 4; i++) {
            int v = Math.round(brightBase[i] * brightPct / 100f);
            if (v < 1 && brightBase[i] > 0) v = 1;
            e[i] = v;
        }
        return e;
    }

    private void switchTab(int idx) {
        currentTab = idx;
        for (int i = 0; i < 4; i++) {
            pages[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            tabIcons[i].setIconColor(i == idx ? C_BLUE : C_HINT);
            tabLabels[i].setTextColor(i == idx ? C_BLUE : C_HINT);
        }
        if (idx == 1) refreshSceneSelection();
        if (idx == 2) refreshSimpleTimerUi();
        if (idx == 3) {
            if (!timerDirty) loadTimerFromState();
            refreshTimerUi();
        }
    }

    private GradientDrawable ovalShape(int fill, int strokeColor, int strokeWidth) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        if (strokeWidth > 0) g.setStroke(dp(strokeWidth), strokeColor);
        return g;
    }

    private int channelCount() {
        if (haveColour >= 1 && haveColour <= 5) return haveColour;
        return 4;
    }

    // ---------------- 色彩页 ----------------

    private View buildColorPage() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(C_PAGE_BG);
        LinearLayout box = column();
        box.setPadding(dp(14), dp(8), dp(14), dp(18));
        sv.addView(box);

        // 电源
        LinearLayout prow = row();
        prow.setGravity(Gravity.END);
        powerBtn = tv("开灯", 0xFFFFFFFF, 14);
        powerBtn.setTypeface(Typeface.DEFAULT_BOLD);
        powerBtn.setGravity(Gravity.CENTER);
        powerBtn.setBackground(rippleBg(shape(C_BLUE, C_BLUE, 0, 18), 0x55FFFFFF));
        powerBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(92), dp(36)));
        powerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!connected) return;
                powerOn = !powerOn;
                powerKnown = true;
                updatePowerUi();
                markPending("onOff", Boolean.valueOf(powerOn));
                ble.sendP0Command(BleLight.buildPowerCommand(powerOn));
                scheduleSync();
            }
        });
        prow.addView(powerBtn);
        box.addView(prow);

        // 色盘
        wheel = new ColorWheelView(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(dp(272), dp(272));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = dp(2);
        box.addView(wheel, wlp);
        wheel.setListener(new ColorWheelView.OnColorChanged() {
            @Override public void onColor(int r, int g, int b, boolean finished) {
                values[0] = r;
                values[1] = g;
                values[2] = b;
                updateChannelUiFromValues();
                if (finished) {
                    setBaseFromValues();
                    sendManualValues();
                }
            }
        });

        // 色块卡片
        LinearLayout swCard = column();
        swCard.setBackground(card(C_BG, 0xFFEDF0F4, 14));
        swCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout sw1 = row();
        for (int i = 0; i < SWATCH_NAMES.length; i++) {
            final int idx = i;
            TextView v = new TextView(this);
            v.setBackground(rippleBg(shape(swatchColor(i), i == 3 ? 0xFFDDE3EA : swatchColor(i), i == 3 ? 1 : 0, 8), 0x33000000));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    int[] s = SWATCH_RGBW[idx];
                    values[0] = s[0];
                    values[1] = s[1];
                    values[2] = s[2];
                    values[3] = s[3];
                    updateChannelUiFromValues();
                    setBaseFromValues();
                    sendManualValues();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) lp.leftMargin = dp(8);
            sw1.addView(v, lp);
            fixedSwatches[i] = v;
        }
        swCard.addView(sw1);
        View swSpace = new View(this);
        swCard.addView(swSpace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        LinearLayout sw2 = row();
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            TextView v = tv("+", C_HINT, 21);
            v.setGravity(Gravity.CENTER);
            v.setBackground(rippleBg(shape(C_BG, 0xFFDDE3EA, 1, 8), 0x22000000));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { onCustomSlotTap(idx); }
            });
            v.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View view) { onCustomSlotLong(idx); return true; }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) lp.leftMargin = dp(8);
            sw2.addView(v, lp);
            customSlots[i] = v;
        }
        swCard.addView(sw2);
        box.addView(swCard);

        // 亮度 + 通道卡片
        LinearLayout ctlCard = column();
        ctlCard.setBackground(card(C_BG, 0xFFEDF0F4, 14));
        ctlCard.setPadding(dp(14), dp(8), dp(14), dp(8));

        LinearLayout brow = row();
        brow.setPadding(0, dp(6), 0, dp(6));
        TextView bl = tv("亮度", C_GRAY, 14);
        bl.setWidth(dp(40));
        brow.addView(bl);
        brightBar = new SeekBar(this);
        brightBar.setMax(99);
        brightBar.setProgress(99);
        setSeekTint(brightBar, C_BLUE);
        brow.addView(brightBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        brightVal = tv("100", C_TEXT, 14);
        brightVal.setGravity(Gravity.END);
        brightVal.setWidth(dp(34));
        brow.addView(brightVal);
        ctlCard.addView(brow);
        brightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                brightVal.setText(String.valueOf(progress + 1));
                if (!fromUser) return;
                applyBrightness(progress + 1);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                brightDragging = true;
                int sum = brightBase[0] + brightBase[1] + brightBase[2] + brightBase[3];
                if (sum == 0) {
                    for (int i = 0; i < 4; i++) brightBase[i] = 100;
                }
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                brightDragging = false;
                saveBrightState();
                sendManualValues();
            }
        });

        View div = new View(this);
        div.setBackgroundColor(0xFFF1F3F6);
        ctlCard.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        // R G B W 滑条
        final String[] names = {"R", "G", "B", "W"};
        final int[] badgeColors = {0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFF222222};
        final int[] seekColors = {0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFF8A9099};
        for (int ch = 0; ch < 4; ch++) {
            final int c = ch;
            LinearLayout r = row();
            r.setPadding(0, dp(9), 0, dp(9));
            TextView badge = tv(names[ch], 0xFFFFFFFF, 11);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(shape(badgeColors[ch], badgeColors[ch], 0, 6));
            r.addView(badge, new LinearLayout.LayoutParams(dp(26), dp(26)));

            SeekBar bar = new SeekBar(this);
            bar.setMax(99);
            bar.setProgress(values[ch] - 1);
            setSeekTint(bar, seekColors[ch]);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.leftMargin = dp(12);
            r.addView(bar, blp);

            TextView val = tv(String.valueOf(values[ch]), C_TEXT, 14);
            val.setGravity(Gravity.END);
            val.setWidth(dp(34));
            r.addView(val);

            chBars[ch] = bar;
            chVals[ch] = val;
            ctlCard.addView(r);

            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int v = progress + 1;
                    values[c] = v;
                    chVals[c].setText(String.valueOf(v));
                    if (fromUser && c < 3) wheel.setRgb(values[0], values[1], values[2]);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { chDragging[c] = true; }
                @Override public void onStopTrackingTouch(SeekBar seekBar) {
                    chDragging[c] = false;
                    setBaseFromValues();
                    sendManualValues();
                }
            });
        }
        box.addView(ctlCard);
        return sv;
    }

    private void updateChannelUiFromValues() {
        for (int ch = 0; ch < 4; ch++) {
            int v = values[ch];
            if (v < 1) v = 1;
            if (v > 100) v = 100;
            if (chBars[ch] != null) {
                if (chBars[ch].getProgress() != v - 1) chBars[ch].setProgress(v - 1);
                chVals[ch].setText(String.valueOf(values[ch]));
            }
        }
        if (wheel != null) wheel.setRgb(values[0], values[1], values[2]);
        refreshSwatches();
        refreshCustomSlots();
    }

    private int swatchColor(int i) {
        if (i == 3) return 0xFFFFFFFF;
        return Color.rgb(SWATCH_RGBW[i][0] * 255 / 100, SWATCH_RGBW[i][1] * 255 / 100, SWATCH_RGBW[i][2] * 255 / 100);
    }

    private boolean sameColor(int[] c) {
        return values[0] == c[0] && values[1] == c[1] && values[2] == c[2] && values[3] == c[3];
    }

    private void refreshSwatches() {
        for (int i = 0; i < 6; i++) {
            TextView v = fixedSwatches[i];
            if (v == null) continue;
            boolean on = sameColor(SWATCH_RGBW[i]);
            int c = swatchColor(i);
            v.setBackground(shape(c, on ? C_TEXT : (i == 3 ? 0xFFDDE3EA : c), on ? 2 : (i == 3 ? 1 : 0), 8));
        }
    }

    private void updatePowerUi() {
        if (powerBtn == null) return;
        if (powerKnown && powerOn) {
            powerBtn.setText("已开灯");
            powerBtn.setTextColor(0xFFFFFFFF);
            powerBtn.setBackground(rippleBg(shape(C_BLUE, C_BLUE, 0, 18), 0x55FFFFFF));
        } else {
            powerBtn.setText(powerKnown ? "已关灯" : "开灯");
            powerBtn.setTextColor(C_BLUE);
            powerBtn.setBackground(rippleBg(shape(C_BG, C_BLUE, 1, 18), 0x222E7CF0));
        }
    }

    private void refreshCustomSlots() {
        for (int i = 0; i < 6; i++) {
            TextView v = customSlots[i];
            if (v == null) continue;
            if (i < customColors.size()) {
                int[] c = customColors.get(i);
                boolean on = sameColor(c);
                v.setText("");
                v.setBackground(shape(mixColor(c), on ? C_TEXT : 0xFFDDE3EA, on ? 2 : 1, 8));
            } else {
                v.setText("+");
                v.setTextColor(C_HINT);
                v.setBackground(rippleBg(shape(C_BG, 0xFFDDE3EA, 1, 8), 0x22000000));
            }
        }
    }

    private void sendManualValues() {
        if (!connected) return;
        int n = channelCount();
        int[] send = manualChannelValues(n);
        for (int i = 0; i < n; i++) {
            markPending("colour" + (i + 1), BleLight.makeChannelArray(lastState, i, 17, send[i]));
        }
        markPending("onOff", Boolean.TRUE);
        markPending("mode", Integer.valueOf(19));
        powerOn = true;
        powerKnown = true;
        updatePowerUi();
        ble.sendP0Command(BleLight.buildChannelCommand(send, lastState));
        scheduleSync();
    }

    // 自定义色块
    private void onCustomSlotTap(int idx) {
        if (idx < customColors.size()) {
            int[] c = customColors.get(idx);
            values[0] = c[0];
            values[1] = c[1];
            values[2] = c[2];
            values[3] = c[3];
            updateChannelUiFromValues();
            setBaseFromValues();
            sendManualValues();
        } else {
            if (customColors.size() >= 6) return;
            customColors.add(new int[]{values[0], values[1], values[2], values[3]});
            saveCustomColors();
            refreshCustomSlots();
        }
    }

    private void onCustomSlotLong(int idx) {
        if (idx < customColors.size()) {
            customColors.remove(idx);
            saveCustomColors();
            refreshCustomSlots();
        }
    }

    private int mixColor(int[] c) {
        int r = Math.min(255, c[0] * 255 / 100 + c[3] * 255 / 100);
        int g = Math.min(255, c[1] * 255 / 100 + c[3] * 255 / 100);
        int b = Math.min(255, c[2] * 255 / 100 + c[3] * 255 / 100);
        if (c[0] + c[1] + c[2] == 0 && c[3] == 0) return 0xFF333333;
        return Color.rgb(r, g, b);
    }

    private void saveCustomColors() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < customColors.size(); i++) {
            int[] c = customColors.get(i);
            if (i > 0) sb.append(';');
            sb.append(c[0]).append(',').append(c[1]).append(',').append(c[2]).append(',').append(c[3]);
        }
        prefs.edit().putString("colors", sb.toString()).apply();
    }

    private void loadCustomColors() {
        customColors.clear();
        String s = prefs.getString("colors", "");
        if (s.length() == 0) return;
        for (String part : s.split(";")) {
            String[] p = part.split(",");
            if (p.length == 4) {
                try {
                    customColors.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])});
                } catch (Exception ignored) {}
            }
        }
    }

    // ---------------- 情景页 ----------------

    private View buildScenePage() {
        LinearLayout page = column();
        page.setBackgroundColor(C_PAGE_BG);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        sceneGrid = column();
        sceneGrid.setPadding(dp(10), dp(8), dp(10), dp(8));
        sv.addView(sceneGrid);
        page.addView(sv);

        LinearLayout btns = row();
        btns.setPadding(dp(16), dp(8), dp(16), dp(16));
        TextView reset = button("重置", false);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                customScenes.clear();
                saveCustomScenes();
                rebuildSceneGrid();
            }
        });
        TextView add = button("添加", true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (customScenes.size() >= 6) {
                    showBubble("最多 6 个自定义情景");
                    return;
                }
                customScenes.add(new int[]{values[0], values[1], values[2], values[3]});
                saveCustomScenes();
                rebuildSceneGrid();
            }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        lp1.rightMargin = dp(12);
        btns.addView(reset, lp1);
        btns.addView(add, new LinearLayout.LayoutParams(0, dp(48), 1f));
        page.addView(btns);

        rebuildSceneGrid();
        return page;
    }

    private void rebuildSceneGrid() {
        if (sceneGrid == null) return;
        sceneGrid.removeAllViews();
        sceneCells.clear();
        int total = PRESET_NAMES.length + customScenes.size();
        int rows = (total + 2) / 3;
        int cell = 0;
        for (int r = 0; r < rows; r++) {
            LinearLayout rr = row();
            rr.setGravity(Gravity.TOP);
            for (int c = 0; c < 3; c++) {
                View cellView;
                if (cell < PRESET_NAMES.length) {
                    cellView = buildSceneCell(PRESET_NAMES[cell], PRESET_IMGS[cell], PRESET_ATTRS[cell], PRESET_MODES[cell], false, -1);
                } else if (cell < total) {
                    int ci = cell - PRESET_NAMES.length;
                    cellView = buildSceneCell("自定义" + (ci + 1), 0, customScenes.get(ci), 13 + ci, true, ci);
                } else {
                    cellView = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.leftMargin = dp(4);
                lp.rightMargin = dp(4);
                lp.topMargin = dp(4);
                lp.bottomMargin = dp(4);
                rr.addView(cellView, lp);
                cell++;
            }
            sceneGrid.addView(rr);
        }
        refreshSceneSelection();
    }

    private View buildSceneCell(final String name, int imgRes, final int[] attrs, final int modeValue, final boolean custom, final int customIdx) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(card(C_BG, 0xFFEDF0F4, 14));
        box.setPadding(dp(4), dp(12), dp(4), dp(10));

        final FrameLayout circleBox = new FrameLayout(this);
        circleBox.setLayoutParams(new LinearLayout.LayoutParams(dp(76), dp(76)));
        if (custom) {
            View dot = new View(this);
            dot.setBackground(ovalShape(mixColor(attrs), 0, 0));
            circleBox.addView(dot, new FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageResource(imgRes);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            circleBox.addView(iv, new FrameLayout.LayoutParams(dp(70), dp(70), Gravity.CENTER));
        }
        box.addView(circleBox);

        TextView label = tv(name, C_TEXT, 13);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, dp(8), 0, 0);
        box.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Object tag = custom ? Integer.valueOf(customIdx) : Integer.valueOf(modeValue);
        box.setTag(tag);
        sceneCells.add(box);

        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { applyScene(attrs, modeValue); }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (custom) {
                    customScenes.remove(customIdx);
                    saveCustomScenes();
                    rebuildSceneGrid();
                    return true;
                }
                return false;
            }
        });
        return box;
    }

    private void refreshSceneSelection() {
        if (sceneCells == null) return;
        for (int i = 0; i < sceneCells.size(); i++) {
            View box = sceneCells.get(i);
            Object tag = box.getTag();
            boolean active = false;
            if (tag instanceof Integer && mode != 1) {
                int v = (Integer) tag;
                if (i < PRESET_NAMES.length) active = (v == PRESET_MODES[i] && mode == v);
                else active = (mode == 13 + (i - PRESET_NAMES.length));
            }
            box.setBackground(active ? shape(0xFFF2F7FF, C_BLUE, 2, 14) : card(C_BG, 0xFFEDF0F4, 14));
        }
    }

    private void applyScene(int[] attrs, int modeValue) {
        if (!connected) return;
        int n = channelCount();
        for (int i = 0; i < 4 && i < n; i++) values[i] = attrs[i];
        mode = modeValue;
        powerOn = true;
        powerKnown = true;
        updatePowerUi();
        updateChannelUiFromValues();
        setBaseFromValues();
        for (int ch = 0; ch < n; ch++) {
            markPending("colour" + (ch + 1), BleLight.makeChannelArray(lastState, ch, modeValue - 2, attrs[ch]));
        }
        markPending("mode", Integer.valueOf(modeValue));
        markPending("onOff", Boolean.TRUE);
        ble.sendP0Command(BleLight.buildSceneCommand(modeValue, attrs, haveColour, lastState));
        refreshSceneSelection();
        scheduleSync();
    }

    private void saveCustomScenes() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < customScenes.size(); i++) {
            int[] c = customScenes.get(i);
            if (i > 0) sb.append(';');
            sb.append(c[0]).append(',').append(c[1]).append(',').append(c[2]).append(',').append(c[3]);
        }
        prefs.edit().putString("scenes", sb.toString()).apply();
    }

    private void loadCustomScenes() {
        customScenes.clear();
        String s = prefs.getString("scenes", "");
        if (s.length() == 0) return;
        for (String part : s.split(";")) {
            String[] p = part.split(",");
            if (p.length == 4) {
                try {
                    customScenes.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])});
                } catch (Exception ignored) {}
            }
        }
    }

    // ---------------- 简易定时页 ----------------

    private View buildSimpleTimerPage() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(C_PAGE_BG);
        LinearLayout box = column();
        box.setPadding(dp(14), dp(12), dp(14), dp(20));
        sv.addView(box);

        LinearLayout statusRow = row();
        stStatus = tv("定时运行中", C_BLUE, 12);
        stStatus.setTypeface(Typeface.DEFAULT_BOLD);
        stStatus.setPadding(dp(12), dp(5), dp(12), dp(5));
        stStatus.setBackground(shape(0xFFEAF1FE, 0xFFEAF1FE, 0, 13));
        stStatus.setVisibility(View.GONE);
        statusRow.addView(stStatus);
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srp.bottomMargin = dp(10);
        box.addView(statusRow, srp);

        LinearLayout cardBox = column();
        cardBox.setBackground(card(C_BG, 0xFFEDF0F4, 14));

        stOnVal = tv("00:00", C_TEXT, 16);
        stOffVal = tv("00:00", C_TEXT, 16);
        stLoopVal = tv(LOOP_NAMES[0], C_TEXT, 16);

        cardBox.addView(settingRow("开灯时间", stOnVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                TimePickerDialog d = new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                        stOn = hourOfDay * 60 + minute;
                        stOnVal.setText(fmtTime(stOn));
                        saveTimerPrefs();
                        refreshSimpleTimerUi();
                    }
                }, stOn < 0 ? 8 : stOn / 60, stOn < 0 ? 0 : stOn % 60, true);
                d.show();
            }
        }));
        View d1 = new View(this);
        d1.setBackgroundColor(0xFFF1F3F6);
        LinearLayout.LayoutParams d1lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        d1lp.leftMargin = dp(16);
        d1lp.rightMargin = dp(16);
        cardBox.addView(d1, d1lp);

        cardBox.addView(settingRow("关灯时间", stOffVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                TimePickerDialog d = new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                        stOff = hourOfDay * 60 + minute;
                        stOffVal.setText(fmtTime(stOff));
                        saveTimerPrefs();
                        refreshSimpleTimerUi();
                    }
                }, stOff < 0 ? 18 : stOff / 60, stOff < 0 ? 0 : stOff % 60, true);
                d.show();
            }
        }));
        View d2 = new View(this);
        d2.setBackgroundColor(0xFFF1F3F6);
        LinearLayout.LayoutParams d2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        d2lp.leftMargin = dp(16);
        d2lp.rightMargin = dp(16);
        cardBox.addView(d2, d2lp);

        cardBox.addView(settingRow("循环", stLoopVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("循环")
                        .setSingleChoiceItems(LOOP_NAMES, stLoop, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                stLoop = which;
                                stLoopVal.setText(LOOP_NAMES[which]);
                                saveTimerPrefs();
                                dialog.dismiss();
                            }
                        })
                        .show();
            }
        }));
        box.addView(cardBox);

        stBtn = button("开启定时", true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        blp.topMargin = dp(22);
        box.addView(stBtn, blp);
        stBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!connected) return;
                if (mode == 1) {
                    exitTiming();
                } else {
                    if (stOn < 0 || stOff < 0) {
                        showBubble("请先设置开灯时间和关灯时间");
                        return;
                    }
                    if (stOn == stOff) {
                        showBubble("开灯时间和关灯时间不能相同");
                        return;
                    }
                    applySimpleTimer();
                }
            }
        });

        TextView tip = tv("开启后按设定时间自动开灯、关灯；当前亮度取自「色彩」页。", C_HINT, 12);
        tip.setPadding(dp(4), dp(14), dp(4), 0);
        box.addView(tip);

        refreshSimpleTimerUi();
        return sv;
    }

    private View settingRow(String label, TextView value, View.OnClickListener click) {
        LinearLayout r = row();
        r.setPadding(dp(16), 0, dp(14), 0);
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        TextView l = tv(label, C_TEXT, 16);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(value);
        TextView arrow = tv(">", C_HINT, 15);
        arrow.setPadding(dp(10), 0, 0, 0);
        r.addView(arrow);
        r.setOnClickListener(click);
        return r;
    }

    private View space(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    private String fmtTime(int minutes) {
        if (minutes < 0) minutes = 0;
        return String.format("%02d:%02d", (minutes / 60) % 24, minutes % 60);
    }

    private void refreshSimpleTimerUi() {
        if (stOnVal == null) return;
        stOnVal.setText(stOn < 0 ? "00:00" : fmtTime(stOn));
        stOffVal.setText(stOff < 0 ? "00:00" : fmtTime(stOff));
        String loopName = LOOP_NAMES[Math.max(0, Math.min(LOOP_NAMES.length - 1, stLoop))];
        stLoopVal.setText(loopName);
        boolean active = mode == 1;
        if (stStatus != null) {
            stStatus.setVisibility(active ? View.VISIBLE : View.GONE);
            if (active) stStatus.setText("定时运行中 · " + loopName);
        }
        if (active) {
            stBtn.setText("关闭定时");
            stBtn.setTextColor(C_BLUE);
            stBtn.setBackground(rippleBg(shape(C_BG, C_BLUE, 1, 14), 0x222E7CF0));
        } else {
            boolean ready = stOn >= 0 && stOff >= 0 && stOn != stOff;
            stBtn.setText("开启定时");
            if (ready) {
                stBtn.setTextColor(0xFFFFFFFF);
                stBtn.setBackground(rippleBg(shape(C_BLUE, C_BLUE, 0, 14), 0x55FFFFFF));
            } else {
                stBtn.setTextColor(0xFFA0A4AB);
                stBtn.setBackground(shape(0xFFE9ECF0, 0xFFE9ECF0, 0, 14));
            }
        }
    }

    private View buildTimerPage() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(C_PAGE_BG);
        LinearLayout box = column();
        box.setPadding(dp(14), dp(12), dp(14), dp(20));
        sv.addView(box);

        // 重复
        LinearLayout wcard = row();
        wcard.setBackground(card(C_BG, 0xFFEDF0F4, 14));
        wcard.setPadding(dp(14), dp(10), dp(14), dp(10));
        TextView wl = tv("重复", C_GRAY, 14);
        wcard.addView(wl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final String[] wnames = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            TextView w = tv(wnames[i], C_GRAY, 13);
            w.setGravity(Gravity.CENTER);
            w.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30)));
            w.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    week[idx] = week[idx] == 1 ? 0 : 1;
                    timerDirty = true;
                    refreshTimerUi();
                }
            });
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) w.getLayoutParams();
            lp.leftMargin = dp(4);
            wcard.addView(w);
            weekViews[i] = w;
        }
        box.addView(wcard);
        box.addView(space(dp(10)));

        // 变化方式
        LinearLayout mcard = row();
        mcard.setBackground(card(C_BG, 0xFFEDF0F4, 14));
        mcard.setPadding(dp(14), dp(10), dp(14), dp(10));
        TextView ml = tv("变化方式", C_GRAY, 14);
        mcard.addView(ml, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        methodGrad = tv("渐变", C_GRAY, 13);
        methodGrad.setGravity(Gravity.CENTER);
        methodGrad.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(30)));
        methodGrad.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { timerMethod = 2; timerDirty = true; refreshTimerUi(); }
        });
        methodJump = tv("跳变", C_GRAY, 13);
        methodJump.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(dp(58), dp(30));
        jlp.leftMargin = dp(6);
        methodJump.setLayoutParams(jlp);
        methodJump.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { timerMethod = 1; timerDirty = true; refreshTimerUi(); }
        });
        mcard.addView(methodGrad);
        mcard.addView(methodJump);
        box.addView(mcard);
        box.addView(space(dp(10)));

        nodeListBox = column();
        box.addView(nodeListBox);

        TextView addBtn = button("添加时间点", false);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        alp.topMargin = dp(4);
        box.addView(addBtn, alp);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (nodes.size() >= 12) {
                    showBubble("最多 12 个时间点");
                    return;
                }
                openNodeDialog(-1);
            }
        });

        LinearLayout btns = row();
        btns.setPadding(0, dp(18), 0, 0);
        TextView exit = button("退出定时", false);
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exitTiming(); }
        });
        TextView save = button("保存并启用", true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveTimer(); }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        lp1.rightMargin = dp(12);
        btns.addView(exit, lp1);
        btns.addView(save, new LinearLayout.LayoutParams(0, dp(48), 1f));
        box.addView(btns);

        TextView tip = tv("每个时间点设置一次亮度，按时间顺序生效；未选星期则不重复执行一次。", C_HINT, 12);
        tip.setPadding(dp(4), dp(14), dp(4), 0);
        box.addView(tip);

        refreshTimerUi();
        return sv;
    }

    private void refreshTimerUi() {
        if (nodeListBox == null) return;
        for (int i = 0; i < 7; i++) {
            TextView w = weekViews[i];
            if (w == null) continue;
            boolean on = week[i] == 1;
            w.setTextColor(on ? 0xFFFFFFFF : C_GRAY);
            w.setBackground(shape(on ? C_BLUE : 0xFFF1F3F6, on ? C_BLUE : 0xFFF1F3F6, 0, 15));
        }
        if (methodGrad != null) {
            boolean g = timerMethod != 1;
            methodGrad.setTextColor(g ? 0xFFFFFFFF : C_GRAY);
            methodGrad.setBackground(shape(g ? C_BLUE : 0xFFF1F3F6, g ? C_BLUE : 0xFFF1F3F6, 0, 8));
            methodJump.setTextColor(!g ? 0xFFFFFFFF : C_GRAY);
            methodJump.setBackground(shape(!g ? C_BLUE : 0xFFF1F3F6, !g ? C_BLUE : 0xFFF1F3F6, 0, 8));
        }
        nodeListBox.removeAllViews();
        if (nodes.isEmpty()) {
            LinearLayout emptyCard = column();
            emptyCard.setBackground(card(C_BG, 0xFFEDF0F4, 14));
            emptyCard.setGravity(Gravity.CENTER);
            emptyCard.setPadding(dp(16), dp(26), dp(16), dp(26));
            TextView t1 = tv("还没有时间点", C_GRAY, 14);
            t1.setGravity(Gravity.CENTER);
            emptyCard.addView(t1);
            TextView t2 = tv("点击下方「添加时间点」新建", C_HINT, 12);
            t2.setGravity(Gravity.CENTER);
            t2.setPadding(0, dp(6), 0, 0);
            emptyCard.addView(t2);
            nodeListBox.addView(emptyCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        for (int i = 0; i < nodes.size(); i++) {
            final int idx = i;
            final int[] n = nodes.get(i);
            LinearLayout r = row();
            r.setBackground(rippleBg(card(C_BG, 0xFFEDF0F4, 12), 0x14000000));
            r.setPadding(dp(14), dp(11), dp(8), dp(11));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            r.setLayoutParams(rlp);

            LinearLayout texts = column();
            TextView t1 = tv(fmtTime(n[0]), C_TEXT, 17);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(t1);
            TextView t2 = tv("R " + n[1] + "   G " + n[2] + "   B " + n[3] + "   W " + n[4], C_GRAY, 12);
            t2.setPadding(0, dp(3), 0, 0);
            texts.addView(t2);
            r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView del = tv("删除", C_HINT, 13);
            del.setPadding(dp(12), dp(10), dp(10), dp(10));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    nodes.remove(idx);
                    timerDirty = true;
                    refreshTimerUi();
                }
            });
            r.addView(del);
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openNodeDialog(idx); }
            });
            nodeListBox.addView(r);
        }
    }

    private void applySimpleTimer() {
        int[] times;
        int onIdx, offIdx;
        if (stOn < stOff) {
            times = new int[]{stOn, stOff};
            onIdx = 0;
            offIdx = 1;
        } else {
            times = new int[]{stOff, stOn};
            offIdx = 0;
            onIdx = 1;
        }
        int n = channelCount();
        int[][] attrs = new int[n][2];
        int[] chVals = manualChannelValues(n);
        for (int ch = 0; ch < n; ch++) {
            attrs[ch][onIdx] = chVals[ch];
            attrs[ch][offIdx] = 0;
        }
        int[] cycle = LOOP_CYCLE[Math.max(0, Math.min(LOOP_CYCLE.length - 1, stLoop))];
        sendSchedule(times, attrs, cycle, 1, true);
        mode = 1;
        saveTimerPrefs();
        refreshSimpleTimerUi();
        showBubble("定时已开启");
    }

    private void exitTiming() {
        if (!connected) return;
        mode = 19;
        markPending("mode", Integer.valueOf(19));
        ble.sendP0Command(BleLight.buildExitTiming());
        scheduleSync();
        refreshSimpleTimerUi();
        showBubble("定时已关闭");
    }

    private void sendSchedule(int[] times, int[][] attrs, int[] cycle, int method, boolean simple) {
        if (!connected) return;
        markPending("mode", Integer.valueOf(1));
        markPending("nodeNum", Integer.valueOf(times.length));
        for (int i = 0; i < times.length && i < 12; i++) {
            markPending("nodeTime" + (i + 1), Integer.valueOf(times[i]));
        }
        for (int ch = 0; ch < attrs.length; ch++) {
            byte[] arr = new byte[18];
            for (int i = 0; i < times.length && i < 18; i++) arr[i] = (byte) (attrs[ch][i] & 0xff);
            markPending("colour" + (ch + 1), arr);
        }
        ble.sendP0Command(BleLight.buildScheduleData(times, cycle, method));
        ble.sendP0Command(BleLight.buildScheduleMode(times, attrs, haveColour));
        scheduleSync();
    }

    private void saveTimerPrefs() {
        prefs.edit().putInt("stOn", stOn).putInt("stOff", stOff).putInt("stLoop", stLoop).apply();
    }

    // ---------------- 定时页 ----------------

    private void loadTimerFromState() {
        nodes.clear();
        int n = intOf(lastState.get("nodeNum"), 0);
        if (n < 0) n = 0;
        if (n > 12) n = 12;
        int count = channelCount();
        for (int i = 0; i < n; i++) {
            int t = intOf(lastState.get("nodeTime" + (i + 1)), 0);
            int[] node = new int[]{t, 0, 0, 0, 0};
            for (int ch = 0; ch < 4 && ch < count; ch++) {
                Object o = lastState.get("colour" + (ch + 1));
                if (o instanceof byte[] && i < ((byte[]) o).length) node[1 + ch] = ((byte[]) o)[i] & 0xff;
            }
            nodes.add(node);
        }
        Object cyc = lastState.get("cycleDate");
        if (cyc instanceof byte[]) {
            byte[] b = (byte[]) cyc;
            for (int i = 0; i < 7 && i < b.length; i++) week[i] = (b[i] & 0xff) != 0 ? 1 : 0;
        }
        int m = intOf(lastState.get("remark1"), 2);
        timerMethod = (m == 1) ? 1 : 2;
        timerDirty = false;
    }

    private void openNodeDialog(final int index) {
        final int[] cur = index >= 0 ? nodes.get(index).clone() : new int[]{480, values[0], values[1], values[2], values[3]};
        LinearLayout box = column();
        box.setPadding(dp(20), dp(12), dp(20), dp(4));

        final TextView timeBtn = tv("时间  " + fmtTime(cur[0]), C_BLUE, 16);
        timeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        timeBtn.setGravity(Gravity.CENTER);
        timeBtn.setBackground(rippleBg(shape(0xFFF2F7FF, 0xFFDCE7FA, 1, 10), 0x222E7CF0));
        box.addView(timeBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        timeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                TimePickerDialog d = new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                        cur[0] = hourOfDay * 60 + minute;
                        timeBtn.setText("时间  " + fmtTime(cur[0]));
                    }
                }, cur[0] / 60, cur[0] % 60, true);
                d.show();
            }
        });

        final String[] names = {"R", "G", "B", "W"};
        final int[] colors = {0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFF8A9099};
        final int[] badgeColors = {0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFF222222};
        final TextView[] vals = new TextView[4];
        for (int ch = 0; ch < 4; ch++) {
            final int c = ch;
            LinearLayout r = row();
            r.setPadding(0, dp(8), 0, dp(8));
            TextView badge = tv(names[ch], 0xFFFFFFFF, 11);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(shape(badgeColors[ch], badgeColors[ch], 0, 6));
            r.addView(badge, new LinearLayout.LayoutParams(dp(24), dp(24)));
            SeekBar bar = new SeekBar(MainActivity.this);
            bar.setMax(99);
            int v = cur[1 + ch];
            if (v < 1) v = 1;
            if (v > 100) v = 100;
            bar.setProgress(v - 1);
            setSeekTint(bar, colors[ch]);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.leftMargin = dp(10);
            r.addView(bar, blp);
            final TextView val = tv(String.valueOf(cur[1 + ch]), C_TEXT, 14);
            val.setGravity(Gravity.END);
            val.setWidth(dp(34));
            r.addView(val);
            vals[ch] = val;
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    cur[1 + c] = progress + 1;
                    vals[c].setText(String.valueOf(progress + 1));
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { }
            });
            box.addView(r);
        }

        new AlertDialog.Builder(this)
                .setTitle(index < 0 ? "添加时间点" : "编辑时间点")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (index < 0) nodes.add(cur);
                        else nodes.set(index, cur);
                        timerDirty = true;
                        refreshTimerUi();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void saveTimer() {
        if (!connected) return;
        if (nodes.isEmpty()) {
            showBubble("请先添加时间点");
            return;
        }
        List<int[]> sorted = new ArrayList<int[]>(nodes);
        java.util.Collections.sort(sorted, new java.util.Comparator<int[]>() {
            @Override public int compare(int[] a, int[] b) { return a[0] - b[0]; }
        });
        int n = sorted.size();
        int[] times = new int[n];
        int count = channelCount();
        int[][] attrs = new int[count][n];
        for (int i = 0; i < n; i++) {
            int[] node = sorted.get(i);
            times[i] = node[0];
            for (int ch = 0; ch < count; ch++) attrs[ch][i] = node[1 + Math.min(ch, 3)];
        }
        nodes.clear();
        nodes.addAll(sorted);
        int[] cycle = new int[7];
        System.arraycopy(week, 0, cycle, 0, 7);
        sendSchedule(times, attrs, cycle, timerMethod, false);
        mode = 1;
        timerDirty = false;
        refreshTimerUi();
        refreshSimpleTimerUi();
        showBubble("定时已保存并启用");
    }

    private static int intOf(Object o, int def) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try { return Integer.parseInt((String) o); } catch (Exception ignored) {}
        }
        return def;
    }

    private int[] manualChannelValues(int n) {
        int[] out = new int[n];
        if (n == 4) {
            for (int i = 0; i < 4; i++) out[i] = values[i];
        } else if (n == 3) {
            for (int i = 0; i < 3; i++) out[i] = values[i];
        } else if (n == 1) {
            out[0] = values[3];
        } else if (n == 2) {
            out[0] = values[3];
            out[1] = values[2];
        } else {
            for (int i = 0; i < n; i++) out[i] = i < 4 ? values[i] : values[4];
        }
        return out;
    }

    // ---------------- 乐观更新（防滑条回弹） ----------------

    private void markPending(String key, Object value) {
        pendingVals.put(key, value);
        pendingExp.put(key, System.currentTimeMillis() + 4000);
    }

    private void scheduleSync() {
        mainHandlerRemove();
        bleHandlerPostDelayed();
    }

    private final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private void mainHandlerRemove() {
        mainHandler.removeCallbacks(pendingSync);
    }

    private void bleHandlerPostDelayed() {
        mainHandler.postDelayed(pendingSync, 4200);
    }

    private boolean valueMatches(Object expected, Object incoming) {
        if (expected == null || incoming == null) return false;
        if (expected instanceof byte[] && incoming instanceof byte[]) {
            return Arrays.equals((byte[]) expected, (byte[]) incoming);
        }
        if (expected instanceof Boolean && incoming instanceof Boolean) {
            return expected.equals(incoming);
        }
        if (expected instanceof Number && incoming instanceof Number) {
            return ((Number) expected).intValue() == ((Number) incoming).intValue();
        }
        return false;
    }

    private Map<String, Object> filterPending(Map<String, Object> data) {
        long now = System.currentTimeMillis();
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : data.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            Long exp = pendingExp.get(k);
            if (exp != null) {
                if (now < exp.longValue()) {
                    if (valueMatches(pendingVals.get(k), v)) {
                        pendingExp.remove(k);
                        pendingVals.remove(k);
                        out.put(k, v);
                    }
                    // 不匹配：视为旧数据，忽略
                } else {
                    pendingExp.remove(k);
                    pendingVals.remove(k);
                    out.put(k, v);
                }
            } else {
                out.put(k, v);
            }
        }
        return out;
    }

    private void applyValuesToUi() {
        updatePowerUi();
        updateChannelUiFromValues();
        syncBrightUi();
        refreshSimpleTimerUi();
    }

    private void loadPrefs() {
        loadCustomColors();
        loadCustomScenes();
        stOn = prefs.getInt("stOn", -1);
        stOff = prefs.getInt("stOff", -1);
        stLoop = prefs.getInt("stLoop", 0);
        int pct = prefs.getInt("bright_pct", 100);
        String bs = prefs.getString("bright_base", "");
        if (pct >= 1 && pct <= 100 && bs.length() > 0) {
            String[] parts = bs.split(",");
            if (parts.length == 4) {
                try {
                    for (int i = 0; i < 4; i++) brightBase[i] = Integer.parseInt(parts[i]);
                    brightPct = pct;
                    int[] e = expectedBrightValues();
                    for (int i = 0; i < 4; i++) values[i] = e[i];
                } catch (Exception ignored) {}
            }
        }
    }

    // ---------------- BleLight.Listener ----------------

    @Override public void onData(Map<String, Object> data) {
        if (data == null) return;
        Map<String, Object> incoming = filterPending(data);
        if (incoming.isEmpty()) return;
        lastState.putAll(incoming);

        boolean uiChanged = false;
        if (incoming.containsKey("onOff")) {
            Object o = incoming.get("onOff");
            if (o instanceof Boolean) {
                powerOn = (Boolean) o;
                powerKnown = true;
                updatePowerUi();
            }
        }
        if (incoming.containsKey("mode")) {
            int m = intOf(incoming.get("mode"), mode);
            if (m != mode) {
                mode = m;
                refreshSceneSelection();
                refreshSimpleTimerUi();
            }
        }
        if (incoming.containsKey("remark2")) remark2 = intOf(incoming.get("remark2"), remark2);
        if (incoming.containsKey("haveColour")) {
            int hc = intOf(incoming.get("haveColour"), haveColour);
            if (hc >= 1 && hc <= 5) haveColour = hc;
        }
        if (incoming.containsKey("deviceType")) {
            deviceType = intOf(incoming.get("deviceType"), deviceType);
        }

        boolean anyDrag = false;
        for (int i = 0; i < 4; i++) if (chDragging[i]) anyDrag = true;
        if (brightDragging) anyDrag = true;

        boolean hasColour = false;
        for (String k : incoming.keySet()) if (k.startsWith("colour")) hasColour = true;

        if (hasColour && mode != 1 && !anyDrag) {
            int idx = (mode >= 2 && mode <= 19) ? mode - 2 : 17;
            int n = channelCount();
            int[] nv = new int[]{values[0], values[1], values[2], values[3]};
            for (int i = 0; i < n && i < 4; i++) {
                Object o = incoming.get("colour" + (i + 1));
                if (o instanceof byte[]) {
                    byte[] arr = (byte[]) o;
                    if (idx < arr.length) {
                        int v = arr[idx] & 0xff;
                        if (v < 1) v = 1;
                        if (v > 100) v = 100;
                        nv[i] = v;
                    }
                }
            }
            if (n == 1) {
                Object o = incoming.get("colour1");
                if (o instanceof byte[]) {
                    byte[] arr = (byte[]) o;
                    if (idx < arr.length) {
                        int v = arr[idx] & 0xff;
                        if (v < 1) v = 1;
                        if (v > 100) v = 100;
                        nv[3] = v;
                    }
                }
            }
            boolean same = nv[0] == values[0] && nv[1] == values[1] && nv[2] == values[2] && nv[3] == values[3];
            if (!same) {
                boolean keepBright = false;
                if (brightPct < 100) {
                    int[] exp = expectedBrightValues();
                    keepBright = nv[0] == exp[0] && nv[1] == exp[1] && nv[2] == exp[2] && nv[3] == exp[3];
                }
                for (int i = 0; i < 4; i++) values[i] = nv[i];
                if (keepBright) {
                    syncBrightUi();
                } else {
                    setBaseFromValues();
                }
                updateChannelUiFromValues();
                uiChanged = true;
            }
        }

        if (incoming.containsKey("nodeNum") || incoming.containsKey("nodeTime1") || incoming.containsKey("cycleDate") || incoming.containsKey("remark1")) {
            if (!timerDirty && currentTab == 3) {
                loadTimerFromState();
                refreshTimerUi();
            }
        }
        if (incoming.containsKey("nodeNum") || incoming.containsKey("cycleDate") || incoming.containsKey("remark1")) {
            refreshSimpleTimerUi();
        }

    }

    // ---------------- 设备列表 ----------------

    private static class DeviceRow {
        String mac;
        View view;
    }

    private final List<DeviceRow> deviceRows = new ArrayList<DeviceRow>();

    private void addDeviceRow(final String name, final String mac, final String pk, int rssi, final boolean needAuth) {
        for (DeviceRow r : deviceRows) if (r.mac.equals(mac)) return;
        DeviceRow row = new DeviceRow();
        row.mac = mac;

        LinearLayout box = row();
        box.setBackground(rippleBg(card(C_BG, 0xFFEDF0F4, 14), 0x14000000));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.bottomMargin = dp(8);
        box.setLayoutParams(boxLp);

        TextView icon = tv("灯", C_BLUE, 14);
        icon.setTypeface(Typeface.DEFAULT_BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(ovalShape(0xFFEAF1FE, 0, 0));
        box.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout texts = column();
        texts.setPadding(dp(12), 0, 0, 0);
        TextView t1 = tv(name, C_TEXT, 16);
        t1.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t1);
        TextView t2 = tv(mac + "   " + rssi + " dBm", C_HINT, 12);
        t2.setPadding(0, dp(3), 0, 0);
        texts.addView(t2);
        box.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView go = tv("连接", C_BLUE, 14);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(go);

        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ble.stopScan();
                ble.connect(mac, pk, needAuth);
            }
        });

        row.view = box;
        deviceRows.add(row);
        deviceList.addView(box);
    }

    @Override public void onScanState(boolean scanning) {
        btnScan.setText(scanning ? "停止" : "扫描");
        if (scanEmpty != null) {
            scanEmpty.setVisibility(!scanning && deviceRows.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    @Override public void onDevice(String name, String mac, String pk, int rssi, boolean needAuth) {
        addDeviceRow(name, mac, pk, rssi, needAuth);
        if (scanEmpty != null) scanEmpty.setVisibility(View.GONE);
    }

    @Override public void onLinkState(String text) {
        if ("已连接".equals(text)) showBubble("已连接");
    }

    @Override public void onConnected() {
        connected = true;
        btnScan.setText("断开");
        scanScroll.setVisibility(View.GONE);
        devicePage.setVisibility(View.VISIBLE);
        lastState.clear();
        pendingVals.clear();
        pendingExp.clear();
        powerKnown = false;
        updatePowerUi();
        switchTab(currentTab);
    }

    @Override public void onDisconnected(String reason) {
        connected = false;
        btnScan.setText("扫描");
        devicePage.setVisibility(View.GONE);
        scanScroll.setVisibility(View.VISIBLE);
        powerKnown = false;
        pendingVals.clear();
        pendingExp.clear();
        updatePowerUi();
        if (scanEmpty != null) scanEmpty.setVisibility(deviceRows.isEmpty() ? View.VISIBLE : View.GONE);
        if (!TextUtils.isEmpty(reason) && !reason.equals("已断开")) showBubble(reason);
    }

    private void clearDevices() {
        deviceList.removeAllViews();
        deviceRows.clear();
    }

    // ---------------- 权限 / 蓝牙 ----------------

    private boolean checkAndRequestPermissions() {
        List<String> need = new ArrayList<String>();
        if (Build.VERSION.SDK_INT >= 31) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.BLUETOOTH_SCAN);
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (need.isEmpty()) return true;
        requestPermissions(need.toArray(new String[0]), REQ_PERM);
        return false;
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            boolean all = grantResults.length > 0;
            for (int g : grantResults) if (g != PackageManager.PERMISSION_GRANTED) all = false;
            if (all) ensureBluetoothAndScan();
            else showBubble("缺少蓝牙权限，请在系统设置中授予");
        }
    }

    private void ensureBluetoothAndScan() {
        if (!ble.hasAdapter()) {
            showBubble("此设备不支持蓝牙");
            return;
        }
        if (!ble.isEnabled()) {
            showBubble("请开启蓝牙");
            try {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_BT);
            } catch (Exception e) {
                showBubble("请手动开启蓝牙");
            }
            return;
        }
        clearDevices();
        ble.startScan();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BT) {
            if (ble.isEnabled()) {
                clearDevices();
                ble.startScan();
            } else {
                showBubble("蓝牙未开启");
            }
        }
    }

    // ---------------- 检查更新 ----------------

    private String versionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "0" : pi.versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    private void checkUpdate(final boolean manual) {
        if (updateChecking) return;
        updateChecking = true;
        final String cur = versionName();
        if (manual) showBubble("正在检查更新...");
        UpdateManager.check(this, cur, new UpdateManager.Callback() {
            @Override public void onResult(final UpdateManager.Info info, final boolean checked) {
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        updateChecking = false;
                        if (info == null) {
                            if (manual) {
                                showBubble(checked ? "已是最新版本 v" + cur : "检查更新失败，请检查网络");
                            }
                            return;
                        }
                        String skipped = prefs.getString("skip_version", "");
                        if (!manual && info.version.equals(skipped)) return;
                        showUpdateDialog(info);
                    }
                });
            }
        });
    }

    private void showUpdateDialog(final UpdateManager.Info info) {
        StringBuilder msg = new StringBuilder();
        if (info.changelog != null && info.changelog.trim().length() > 0) {
            msg.append(info.changelog.trim());
        } else {
            msg.append("发现新版本 v").append(info.version);
        }
        msg.append("\n\n版本：v").append(info.version);
        if (info.size > 0) msg.append("   大小：").append(humanSize(info.size));
        msg.append("   来源：").append(info.source);
        new AlertDialog.Builder(this)
                .setTitle("发现新版本")
                .setMessage(msg.toString())
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) { startDownload(info); }
                })
                .setNegativeButton("稍后", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putString("skip_version", info.version).apply();
                    }
                })
                .show();
    }

    private String humanSize(long bytes) {
        if (bytes >= 1024 * 1024) return String.format("%.1f MB", bytes / 1048576.0);
        if (bytes >= 1024) return String.format("%.0f KB", bytes / 1024.0);
        return bytes + " B";
    }

    private void startDownload(UpdateManager.Info info) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                showBubble("系统下载服务不可用");
                return;
            }
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(info.download));
            req.setTitle("水族灯 v" + info.version);
            req.setDescription("正在下载更新");
            req.setMimeType("application/vnd.android.package-archive");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "rgbw-light-" + info.version + ".apk");
            downloadId = dm.enqueue(req);
            showBubble("开始下载更新 v" + info.version);
        } catch (Exception e) {
            showBubble("无法开始下载：" + e.getMessage());
        }
    }

    private void installApk(Uri uri) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            showBubble("请在通知栏或下载目录中手动安装");
        }
    }

    private long lastBackTime = 0;

    @Override public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (now - lastBackTime < 2000) {
            finish();
        } else {
            lastBackTime = now;
            showBubble("再按一次返回桌面");
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (receiverRegistered) {
            try { unregisterReceiver(downloadReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        if (ble != null) {
            try { ble.stopScan(); ble.disconnect(); } catch (Exception ignored) {}
        }
    }
}
