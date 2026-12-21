package com.qiquhao.rgbwlight;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gizwits BLE 水族灯客户端（var_len P0 协议）。
 * GATT: service 0xabf0, characteristic 0xabf7 (write + notify)。
 */
public class BleLight {

    public interface Listener {
        void onScanState(boolean scanning);
        void onDevice(String name, String mac, String pk, int rssi, boolean needAuth);
        void onLinkState(String text);
        void onConnected();
        void onDisconnected(String reason);
        void onData(Map<String, Object> data);
    }

    private static final UUID UUID_SERVICE = UUID.fromString("0000abf0-0000-1000-8000-00805f9b34fb");
    private static final UUID UUID_CHAR = UUID.fromString("0000abf7-0000-1000-8000-00805f9b34fb");
    private static final UUID UUID_CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    // 支持的产品（均为同一套水族灯数据点）
    private static final Map<String, Integer> PK_EXTRA_LEN = new HashMap<String, Integer>();
    static {
        PK_EXTRA_LEN.put("1bddf9a6c43145be81c8a7f90955b613", 12); // SaveLight
        PK_EXTRA_LEN.put("7b000da4ca4f4270b46a802bc5def44b", 36); // mesh_group
        PK_EXTRA_LEN.put("894de26ffc1d440289de868227c9a45e", 0);
        PK_EXTRA_LEN.put("f718cd32e84d42cc968b27a1c59af1d0", 0);
        PK_EXTRA_LEN.put("783c25d61c0f49a1b4f74cfee3db0337", 0);
        PK_EXTRA_LEN.put("599605dad42045d4aab258e9f08bb7b0", 0);
    }

    // 数据点定义（按 id 顺序 0..34）
    private static final int T_BOOL = 0, T_U8 = 1, T_U16 = 2, T_U32 = 3, T_BIN = 4;
    private static final String[] DP_NAME = {
            "onOff", "mesh", "remark4", "haveColour", "nodeNum", "mode", "deviceType",
            "remark1", "remark2", "remark5", "remark6",
            "nodeTime1", "nodeTime2", "nodeTime3", "nodeTime4", "nodeTime5", "nodeTime6",
            "nodeTime7", "nodeTime8", "nodeTime9", "nodeTime10", "nodeTime11", "nodeTime12",
            "timestamp",
            "colour1", "colour2", "colour3", "colour4", "colour5", "colour6", "colour7", "colour8",
            "cycleDate", "remark3", "SaveLight"
    };
    private static final int[] DP_TYPE = {
            T_BOOL, T_BOOL, T_BOOL, T_U8, T_U8, T_U8, T_U8,
            T_U8, T_U8, T_U8, T_U8,
            T_U16, T_U16, T_U16, T_U16, T_U16, T_U16,
            T_U16, T_U16, T_U16, T_U16, T_U16, T_U16,
            T_U32,
            T_BIN, T_BIN, T_BIN, T_BIN, T_BIN, T_BIN, T_BIN, T_BIN,
            T_BIN, T_BIN, T_BIN
    };
    private static final int[] DP_BIN_LEN = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0,
            18, 18, 18, 18, 18, 18, 18, 18,
            7, 10, 12
    };
    private static final int[] DP_ADD = {
            0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };
    private static final int DP_COUNT = 35;
    private static final int FLAG_BYTES = 5; // ceil(35/8)

    private final Context appCtx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread writerThread;
    private final Handler writerHandler;

    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private boolean scanning = false;
    private final Set<String> seen = new HashSet<String>();

    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic charWrite;
    private String connectMac;
    private String connectPk;
    private boolean needAuth = true;
    private int mtu = 20;
    private int state = 0; // 0 idle, 1 connecting, 2 passcode, 3 login, 4 ready
    private byte[] passcode;
    private int sn = 1;
    private final ByteArrayOutputStream rx = new ByteArrayOutputStream();
    private final List<byte[]> txQueue = new ArrayList<byte[]>();
    private boolean writing = false;

    private int passcodeRetry = 0;
    private final Runnable passcodeTimeout = new Runnable() {
        @Override public void run() {
            if (state == 2) {
                if (passcodeRetry < 1) {
                    passcodeRetry++;
                    sendFrame(0, 0x0006, new byte[0]);
                    main.postDelayed(this, 5000);
                    return;
                }
                main.post(new Runnable() { @Override public void run() {
                    listener.onLinkState("获取密钥超时");
                    listener.onDisconnected("获取密钥超时");
                }});
                disconnectInternal();
            } else if (state == 3) {
                main.post(new Runnable() { @Override public void run() {
                    listener.onLinkState("登录超时");
                    listener.onDisconnected("登录超时");
                }});
                disconnectInternal();
            }
        }
    };

    public BleLight(Context ctx, Listener l) {
        this.appCtx = ctx.getApplicationContext();
        this.listener = l;
        this.writerThread = new HandlerThread("ble-writer");
        this.writerThread.start();
        this.writerHandler = new Handler(this.writerThread.getLooper());
        BluetoothManager bm = (BluetoothManager) appCtx.getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm != null) adapter = bm.getAdapter();
    }

    public boolean hasAdapter() { return adapter != null; }
    public boolean isEnabled() { return adapter != null && adapter.isEnabled(); }
    public boolean isConnected() { return state == 4; }
    public boolean isScanning() { return scanning; }
    public String getConnectMac() { return connectMac; }

    public void startScan() {
        if (adapter == null || !adapter.isEnabled()) {
            listener.onLinkState("蓝牙未开启");
            return;
        }
        if (scanning) return;
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { listener.onLinkState("无法启动扫描"); return; }
        seen.clear();
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();
        try {
            scanner.startScan(null, settings, scanCallback);
            scanning = true;
            listener.onScanState(true);
            listener.onLinkState("正在扫描...");
            main.postDelayed(stopScanRunnable, 8000);
        } catch (Exception e) {
            listener.onLinkState("扫描失败: " + e.getMessage());
        }
    }

    private final Runnable stopScanRunnable = new Runnable() {
        @Override public void run() { stopScan(); }
    };

    public void stopScan() {
        main.removeCallbacks(stopScanRunnable);
        if (!scanning) return;
        scanning = false;
        try { if (scanner != null) scanner.stopScan(scanCallback); } catch (Exception ignored) {}
        listener.onScanState(false);
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            byte[] raw = result.getScanRecord() != null ? result.getScanRecord().getBytes() : null;
            if (raw == null) return;
            AdvInfo info = parseAdv(raw);
            if (info == null || info.pk == null) return;
            BluetoothDevice dev = result.getDevice();
            String mac = dev.getAddress();
            if (mac == null) return;
            String name = null;
            try { name = dev.getName(); } catch (Exception ignored) {}
            if (name == null && result.getScanRecord() != null) name = result.getScanRecord().getDeviceName();
            if (name == null || name.length() == 0) name = "水族灯";
            final String fname = name, fmac = mac, fpk = info.pk;
            final int rssi = result.getRssi();
            final boolean fNeed = info.needAuth;
            if (seen.add(fmac)) {
                main.post(new Runnable() { @Override public void run() {
                    listener.onDevice(fname, fmac, fpk, rssi, fNeed);
                }});
            }
            if (!scanning) return;
            // 只有一个设备时自动连接
            if (seen.size() == 1) {
                final String autoMac = fmac;
                main.postDelayed(new Runnable() { @Override public void run() {
                    if (scanning && seen.size() == 1 && state == 0) {
                        stopScan();
                        connect(autoMac, fpk, fNeed);
                    }
                }}, 1200);
            }
        }
        @Override public void onScanFailed(int errorCode) {
            scanning = false;
            listener.onScanState(false);
            listener.onLinkState("扫描失败(" + errorCode + ")");
        }
    };

    private static class AdvInfo {
        String mac;
        String pk;
        boolean needAuth = true;
    }

    private static String toHex(byte[] b, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append(String.format("%02x", b[off + i] & 0xff));
        return sb.toString();
    }

    private static AdvInfo parseAdv(byte[] raw) {
        List<byte[]> ads = new ArrayList<byte[]>();
        ByteArrayOutputStream mfr = new ByteArrayOutputStream();
        int i = 0;
        try {
            while (i < raw.length) {
                int l = raw[i] & 0xff;
                if (l == 0) break;
                if (i + 1 + l > raw.length) break;
                byte[] ad = Arrays.copyOfRange(raw, i + 1, i + 1 + l);
                ads.add(ad);
                if ((ad[0] & 0xff) == 0xff && ad.length > 1) {
                    mfr.write(ad, 1, ad.length - 1);
                }
                i += l + 1;
            }
        } catch (Exception e) { return null; }
        byte[] m = mfr.toByteArray();
        AdvInfo info = new AdvInfo();
        if (m.length >= 22 && m.length <= 24) oldParse(ads, info);
        if (m.length > 24) newParse(m, info);
        if (info.pk == null) return null;
        return info;
    }

    private static void newParse(byte[] b, AdvInfo info) {
        int i = 0;
        while (i < b.length) {
            int l = b[i] & 0xff;
            if (l <= 0 || b.length < i + l + 1) return;
            if (l >= 6 && l <= 8) {
                info.mac = toHex(b, i + 1, l);
            } else if (l == 16) {
                info.pk = toHex(b, i + 1, 16);
            } else if (l == 1) {
                int f = b[i + 1] & 0xff;
                info.needAuth = ((f >> 1) & 1) == 0;
            }
            i += l + 1;
        }
    }

    private static void oldParse(List<byte[]> ads, AdvInfo info) {
        for (byte[] ad : ads) {
            if (ad.length == 0 || (ad[0] & 0xff) != 0xff) continue;
            if (ad.length == 17) {
                info.pk = toHex(ad, 1, 16);
            } else if (ad.length == 25) {
                info.pk = toHex(ad, 9, 16);
            } else if (ad.length == 2) {
                // workStatus
            }
        }
    }

    public void connect(String mac, String pk, boolean needAuthFlag) {
        if (adapter == null) return;
        if (state != 0) disconnectInternal();
        connectMac = mac;
        connectPk = pk;
        needAuth = needAuthFlag;
        mtu = 20;
        passcodeRetry = 0;
        rx.reset();
        synchronized (txQueue) { txQueue.clear(); }
        state = 1;
        listener.onLinkState("正在连接...");
        try {
            BluetoothDevice dev = adapter.getRemoteDevice(mac);
            gatt = dev.connectGatt(appCtx, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
        } catch (Exception e) {
            state = 0;
            listener.onLinkState("连接失败");
            listener.onDisconnected("连接失败: " + e.getMessage());
        }
    }

    public void disconnect() {
        stopScan();
        disconnectInternal();
        listener.onLinkState("未连接");
        listener.onDisconnected("已断开");
    }

    private void disconnectInternal() {
        main.removeCallbacks(passcodeTimeout);
        state = 0;
        synchronized (txQueue) { txQueue.clear(); }
        if (gatt != null) {
            try { gatt.disconnect(); } catch (Exception ignored) {}
            try { gatt.close(); } catch (Exception ignored) {}
            gatt = null;
        }
        charWrite = null;
        rx.reset();
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                main.post(new Runnable() { @Override public void run() {
                    listener.onLinkState("已连接，协商 MTU...");
                }});
                if (!g.requestMtu(515)) {
                    try { g.discoverServices(); } catch (Exception ignored) {}
                } else {
                    main.postDelayed(new Runnable() { @Override public void run() {
                        if (state == 1 && charWrite == null && gatt != null) {
                            try { gatt.discoverServices(); } catch (Exception ignored) {}
                        }
                    }}, 900);
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                boolean was = state != 0;
                disconnectInternal();
                if (was) {
                    main.post(new Runnable() { @Override public void run() {
                        listener.onLinkState("连接已断开");
                        listener.onDisconnected("连接已断开");
                    }});
                }
            }
        }

        @Override public void onMtuChanged(BluetoothGatt g, int newMtu, int status) {
            if (status == 0 && newMtu > 23) mtu = newMtu - 3;
            if (mtu < 20) mtu = 20;
            try { g.discoverServices(); } catch (Exception ignored) {}
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (status != 0) { fail("发现服务失败(" + status + ")"); return; }
            BluetoothGattCharacteristic ch = null;
            List<BluetoothGattService> services = g.getServices();
            if (services != null) {
                for (BluetoothGattService s : services) {
                    if (s.getUuid().equals(UUID_SERVICE) || s.getUuid().toString().contains("abf0")) {
                        ch = s.getCharacteristic(UUID_CHAR);
                        if (ch == null) {
                            for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                                if (c.getUuid().toString().contains("abf7")) { ch = c; break; }
                            }
                        }
                    }
                }
            }
            if (ch == null) {
                // 兜底：全服务搜索
                if (services != null) {
                    for (BluetoothGattService s : services) {
                        for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                            if (c.getUuid().toString().contains("abf7")) ch = c;
                        }
                    }
                }
            }
            if (ch == null) { fail("未找到控制特征 abf7"); return; }
            charWrite = ch;
            try { g.setCharacteristicNotification(ch, true); } catch (Exception ignored) {}
            BluetoothGattDescriptor cccd = ch.getDescriptor(UUID_CCCD);
            if (cccd != null) {
                try {
                    cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    g.writeDescriptor(cccd);
                } catch (Exception ignored) {}
            }
            main.postDelayed(new Runnable() { @Override public void run() {
                if (state == 1) startHandshake();
            }}, 250);
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            byte[] v = c.getValue();
            if (v != null) onRx(v);
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            if (value != null) onRx(value);
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            // 下一包由写线程延迟发送
        }
    };

    private void fail(final String msg) {
        main.post(new Runnable() { @Override public void run() {
            listener.onLinkState(msg);
            listener.onDisconnected(msg);
        }});
        disconnectInternal();
    }

    private void startHandshake() {
        if (!needAuth) {
            markReady();
            return;
        }
        state = 2;
        listener.onLinkState("获取密钥...");
        sendFrame(0, 0x0006, new byte[0]);
        main.removeCallbacks(passcodeTimeout);
        main.postDelayed(passcodeTimeout, 5000);
    }

    private void markReady() {
        main.removeCallbacks(passcodeTimeout);
        state = 4;
        main.post(new Runnable() { @Override public void run() {
            listener.onLinkState("已连接");
            listener.onConnected();
        }});
        requestStatus();
    }

    public void requestStatus() {
        if (state != 4) return;
        byte[] p0 = new byte[]{0x12, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
        sendP0(p0);
    }

    private void sendP0(byte[] p0) {
        int s = sn++;
        if (s > 0x7fffffff) { s = 1; sn = 2; }
        byte[] content = new byte[4 + p0.length];
        content[0] = (byte) ((s >> 24) & 0xff);
        content[1] = (byte) ((s >> 16) & 0xff);
        content[2] = (byte) ((s >> 8) & 0xff);
        content[3] = (byte) (s & 0xff);
        System.arraycopy(p0, 0, content, 4, p0.length);
        sendFrame(0, 0x0093, content);
    }

    private static byte[] frame(int flag, int cmd, byte[] content) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(flag & 0xff);
        body.write((cmd >> 8) & 0xff);
        body.write(cmd & 0xff);
        if (content != null) body.write(content, 0, content.length);
        byte[] b = body.toByteArray();
        int len = b.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0); out.write(0); out.write(0); out.write(3);
        while (true) {
            if (len < 128) { out.write(len); break; }
            out.write((len % 128) | 0x80);
            len = (len - (len % 128)) / 128;
        }
        out.write(b, 0, b.length);
        return out.toByteArray();
    }

    private void sendFrame(int flag, int cmd, byte[] content) {
        final byte[] f = frame(flag, cmd, content);
        synchronized (txQueue) { txQueue.add(f); }
        writerHandler.post(writeRunnable);
    }

    private final Runnable writeRunnable = new Runnable() {
        @Override public void run() {
            while (true) {
                if (writing) return;
                byte[] f;
                synchronized (txQueue) {
                    if (txQueue.isEmpty()) return;
                    f = txQueue.remove(0);
                }
                BluetoothGatt g = gatt;
                BluetoothGattCharacteristic c = charWrite;
                if (g == null || c == null || state == 0) {
                    synchronized (txQueue) { txQueue.clear(); }
                    return;
                }
                writing = true;
                int size = Math.max(20, mtu);
                int off = 0;
                while (off < f.length) {
                    int n = Math.min(size, f.length - off);
                    byte[] chunk = Arrays.copyOfRange(f, off, off + n);
                    boolean ok = false;
                    for (int attempt = 0; attempt < 3 && !ok; attempt++) {
                        try {
                            if (Build.VERSION.SDK_INT >= 33) {
                                c.setValue(chunk);
                            } else {
                                c.setValue(chunk);
                            }
                            ok = g.writeCharacteristic(c);
                        } catch (Exception e) {
                            ok = false;
                        }
                        if (!ok) {
                            try { Thread.sleep(60); } catch (InterruptedException ignored) {}
                        }
                    }
                    off += n;
                    try { Thread.sleep(60); } catch (InterruptedException ignored) {}
                }
                writing = false;
            }
        }
    };

    // ---------------- 收包 ----------------

    private void onRx(byte[] data) {
        synchronized (rx) {
            rx.write(data, 0, data.length);
            while (true) {
                byte[] buf = rx.toByteArray();
                // 找帧头 00 00 00 03
                int start = -1;
                for (int i = 0; i + 3 < buf.length; i++) {
                    if (buf[i] == 0 && buf[i + 1] == 0 && buf[i + 2] == 0 && buf[i + 3] == 3) { start = i; break; }
                }
                if (start < 0) {
                    if (buf.length > 8) rx.reset();
                    return;
                }
                if (start > 0) {
                    rx.reset();
                    rx.write(buf, start, buf.length - start);
                    buf = rx.toByteArray();
                }
                if (buf.length < 6) return;
                // varint 长度
                int p = 4;
                int len = 0, shift = 0;
                boolean complete = false;
                while (p < buf.length && p < 9) {
                    int b = buf[p] & 0xff;
                    len += (b & 0x7f) << shift;
                    p++;
                    if ((b & 0x80) == 0) { complete = true; break; }
                    shift += 7;
                }
                if (!complete) return;
                int total = p + len;
                if (buf.length < total) return;
                byte[] frameBytes = Arrays.copyOfRange(buf, 0, total);
                rx.reset();
                rx.write(buf, total, buf.length - total);
                handleFrame(frameBytes, p, len);
            }
        }
    }

    private void handleFrame(byte[] f, int p, int len) {
        if (len < 3 || p + len > f.length) return;
        int flag = f[p] & 0xff;
        int cmd = ((f[p + 1] & 0xff) << 8) | (f[p + 2] & 0xff);
        byte[] content = Arrays.copyOfRange(f, p + 3, p + len);
        switch (cmd) {
            case 0x0007: {
                if (state == 2) {
                    passcode = content;
                    state = 3;
                    main.post(new Runnable() { @Override public void run() {
                        listener.onLinkState("正在登录...");
                    }});
                    sendFrame(0, 0x0008, passcode);
                    main.removeCallbacks(passcodeTimeout);
                    main.postDelayed(passcodeTimeout, 5000);
                }
                break;
            }
            case 0x0009: {
                if (state == 3) {
                    if (content.length > 0 && content[0] == 0) {
                        markReady();
                    } else {
                        fail("登录被设备拒绝");
                    }
                }
                break;
            }
            case 0x0091: {
                decodeAndPost(content);
                break;
            }
            case 0x0093:
            case 0x0094: {
                if (content.length < 4) break;
                int off = 4;
                if (flag == 1) {
                    if (content.length < 6) break;
                    int l = ((content[4] & 0xff) << 8) | (content[5] & 0xff);
                    off = 6 + l;
                }
                if (off < content.length) {
                    decodeAndPost(Arrays.copyOfRange(content, off, content.length));
                }
                break;
            }
            default:
                break;
        }
    }

    private void decodeAndPost(byte[] p0) {
        if (p0 == null || p0.length < 1 + FLAG_BYTES) return;
        if (p0[0] == 0x12) return; // 读取请求回显，非数据
        final Map<String, Object> map = decodeP0(p0);
        if (map == null || map.isEmpty()) return;
        main.post(new Runnable() { @Override public void run() {
            listener.onData(map);
        }});
    }

    // ---------------- P0 编解码 ----------------

    public static byte[] encodeP0(Map<String, Object> data) {
        boolean[] set = new boolean[DP_COUNT];
        ByteArrayOutputStream bits = new ByteArrayOutputStream();
        int bitCount = 0;
        int bitByte = 0;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int id = 0; id < DP_COUNT; id++) {
            String name = DP_NAME[id];
            if (!data.containsKey(name)) continue;
            Object v = data.get(name);
            if (v == null) continue;
            set[id] = true;
            switch (DP_TYPE[id]) {
                case T_BOOL: {
                    boolean b = (v instanceof Boolean) ? (Boolean) v : ((Number) v).intValue() != 0;
                    if (b) bitByte |= (1 << (bitCount % 8));
                    bitCount++;
                    if (bitCount % 8 == 0) { bits.write(bitByte); bitByte = 0; }
                    break;
                }
                case T_U8:
                case T_U16:
                case T_U32: {
                    long y = (v instanceof Number) ? ((Number) v).longValue() : Long.parseLong(v.toString());
                    long x = y - DP_ADD[id];
                    if (x < 0) x = 0;
                    int n = DP_TYPE[id] == T_U8 ? 1 : (DP_TYPE[id] == T_U16 ? 2 : 4);
                    for (int k = n - 1; k >= 0; k--) bytes.write((int) ((x >> (8 * k)) & 0xff));
                    break;
                }
                case T_BIN: {
                    byte[] b = (v instanceof byte[]) ? (byte[]) v : new byte[0];
                    int need = DP_BIN_LEN[id];
                    for (int k = 0; k < need; k++) bytes.write(k < b.length ? (b[k] & 0xff) : 0);
                    break;
                }
            }
        }
        if (bitByte != 0 || bitCount % 8 != 0) bits.write(bitByte);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x11);
        // flags：按位小端排列后整体大端输出
        byte[] le = new byte[FLAG_BYTES];
        for (int id = 0; id < DP_COUNT; id++) {
            if (set[id]) le[id / 8] |= (1 << (id % 8));
        }
        for (int k = FLAG_BYTES - 1; k >= 0; k--) out.write(le[k] & 0xff);
        byte[] bitArr = bits.toByteArray();
        out.write(bitArr, 0, bitArr.length);
        byte[] valArr = bytes.toByteArray();
        out.write(valArr, 0, valArr.length);
        return out.toByteArray();
    }

    public static Map<String, Object> decodeP0(byte[] p0) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        if (p0 == null || p0.length < 1 + FLAG_BYTES) return map;
        int off = 1;
        byte[] le = new byte[FLAG_BYTES];
        for (int k = 0; k < FLAG_BYTES; k++) le[k] = p0[off + FLAG_BYTES - 1 - k];
        off += FLAG_BYTES;
        boolean[] set = new boolean[DP_COUNT];
        int boolCount = 0;
        for (int id = 0; id < DP_COUNT; id++) {
            set[id] = ((le[id / 8] >> (id % 8)) & 1) != 0;
            if (set[id] && DP_TYPE[id] == T_BOOL) boolCount++;
        }
        int bitBytes = (boolCount + 7) / 8;
        if (off + bitBytes > p0.length) return map;
        int bitPos = 0;
        for (int id = 0; id < DP_COUNT; id++) {
            if (!set[id]) continue;
            int t = DP_TYPE[id];
            if (t == T_BOOL) {
                int b = (p0[off + bitPos / 8] >> (bitPos % 8)) & 1;
                bitPos++;
                map.put(DP_NAME[id], b != 0);
            }
        }
        off += bitBytes;
        for (int id = 0; id < DP_COUNT; id++) {
            if (!set[id]) continue;
            if (id == 34) break; // 不同产品的附加数据点长度不一，忽略
            int t = DP_TYPE[id];
            if (t == T_BOOL) continue;
            if (t == T_U8) {
                if (off + 1 > p0.length) break;
                map.put(DP_NAME[id], ((p0[off] & 0xff) + DP_ADD[id]));
                off += 1;
            } else if (t == T_U16) {
                if (off + 2 > p0.length) break;
                int v = ((p0[off] & 0xff) << 8) | (p0[off + 1] & 0xff);
                map.put(DP_NAME[id], v + DP_ADD[id]);
                off += 2;
            } else if (t == T_U32) {
                if (off + 4 > p0.length) break;
                long v = ((long) (p0[off] & 0xff) << 24) | ((p0[off + 1] & 0xff) << 16)
                        | ((p0[off + 2] & 0xff) << 8) | (p0[off + 3] & 0xff);
                map.put(DP_NAME[id], v);
                off += 4;
            } else if (t == T_BIN) {
                int n = DP_BIN_LEN[id];
                if (off + n > p0.length) break;
                map.put(DP_NAME[id], Arrays.copyOfRange(p0, off, off + n));
                off += n;
            }
        }
        return map;
    }

    public static byte[] makeChannelArray(Map<String, Object> lastState, int ch, int index, int value) {
        byte[] arr = new byte[18];
        if (lastState != null) {
            Object o = lastState.get("colour" + (ch + 1));
            if (o instanceof byte[]) {
                byte[] old = (byte[]) o;
                System.arraycopy(old, 0, arr, 0, Math.min(18, old.length));
            }
        }
        if (index >= 0 && index < 18) {
            int v = value;
            if (v < 0) v = 0;
            if (v > 100) v = 100;
            arr[index] = (byte) v;
        }
        return arr;
    }

    // 构造写命令：RGBW 手动模式（mode 19，索引 17）
    public static byte[] buildChannelCommand(int[] values, Map<String, Object> lastState) {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("onOff", Boolean.TRUE);
        d.put("mode", 19);
        d.put("remark2", 2);
        for (int ch = 0; ch < values.length && ch < 8; ch++) {
            d.put("colour" + (ch + 1), makeChannelArray(lastState, ch, 17, values[ch]));
        }
        return encodeP0(d);
    }

    public static byte[] buildPowerCommand(boolean on) {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("onOff", on);
        return encodeP0(d);
    }

    // 情景/模式：mode=modeValue，亮度写在 colourN[modeValue-2]
    public static byte[] buildSceneCommand(int modeValue, int[] attrs, int haveColour, Map<String, Object> lastState) {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("onOff", Boolean.TRUE);
        d.put("mode", modeValue);
        d.put("remark2", 2);
        int idx = modeValue - 2;
        if (idx < 0) idx = 0;
        if (idx > 17) idx = 17;
        int n = Math.max(1, Math.min(haveColour, 5));
        for (int ch = 0; ch < n; ch++) {
            int v = (attrs != null && ch < attrs.length) ? attrs[ch] : 0;
            d.put("colour" + (ch + 1), makeChannelArray(lastState, ch, idx, v));
        }
        return encodeP0(d);
    }

    // 定时配置（节点时间、循环、跳变/渐变）
    public static byte[] buildScheduleData(int[] times, int[] cycle, int method) {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("nodeNum", times.length);
        for (int i = 0; i < times.length && i < 12; i++) {
            d.put("nodeTime" + (i + 1), times[i]);
        }
        byte[] cyc = new byte[7];
        for (int i = 0; i < 7 && cycle != null && i < cycle.length; i++) cyc[i] = (byte) (cycle[i] != 0 ? 1 : 0);
        d.put("cycleDate", cyc);
        d.put("timestamp", System.currentTimeMillis() / 1000L);
        d.put("remark1", method);
        d.put("remark3", new byte[10]);
        return encodeP0(d);
    }

    // 定时模式启动：mode=1 + 各路曲线（每个节点一个值）
    public static byte[] buildScheduleMode(int[] times, int[][] attrs, int haveColour) {
        Map<String, Object> h = new LinkedHashMap<String, Object>();
        h.put("mode", 1);
        int n = Math.max(1, Math.min(haveColour, 5));
        int cnt = times != null ? times.length : 0;
        for (int ch = 0; ch < n; ch++) {
            byte[] arr = new byte[18];
            for (int i = 0; i < cnt && i < 18; i++) {
                int v = (attrs != null && ch < attrs.length && attrs[ch] != null && i < attrs[ch].length) ? attrs[ch][i] : 0;
                if (v < 0) v = 0;
                if (v > 100) v = 100;
                arr[i] = (byte) v;
            }
            h.put("colour" + (ch + 1), arr);
        }
        return encodeP0(h);
    }

    // 退出定时，回到手动
    public static byte[] buildExitTiming() {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("mode", 19);
        d.put("remark2", 2);
        return encodeP0(d);
    }

    public void sendP0Command(byte[] p0) {
        if (state != 4) return;
        sendP0(p0);
    }
}
