package app.getmeinthere;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class MainActivity extends Activity {
    private TextView out;
    private TextView status;

    // su is found in many places across devices/ROMs; try them all.
    private static final String[] SU_PATHS = {
        "su", "/system/bin/su", "/system/xbin/su", "/sbin/su",
        "/su/bin/su", "/magisk/.core/bin/su", "/debug_ramdisk/su",
        "/vendor/bin/su", "/system/sbin/su"
    };

    private static final String ENABLE_SCRIPT =
        "setprop service.adb.tcp.port 5555\n" +
        "setprop persist.adb.tcp.port 5555\n" +
        "settings put global development_settings_enabled 1\n" +
        "settings put global adb_enabled 1\n" +
        "settings put global adb_wifi_enabled 1\n" +
        "stop adbd\n" +
        "start adbd\n" +
        "sleep 1\n" +
        "echo RESULT port=$(getprop service.adb.tcp.port) adbd=$(getprop init.svc.adbd)\n";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(36, 36, 36, 36);

        TextView title = new TextView(this);
        title.setText("Get Me In There");
        title.setTextSize(28);
        title.setTextColor(Color.WHITE);
        col.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setTextColor(0xFFB0BEC5);
        status.setPadding(0, 12, 0, 8);
        col.addView(status);

        col.addView(button("ENABLE NETWORK ADB (AUTO)", 0xFF1E8E3E, v -> autoEnable()));
        col.addView(button("RUN VIA TERMUX (uses its root)", 0xFF00897B, v -> runViaTermux()));
        col.addView(button("Open Termux", 0xFF37474F, v -> openTermux()));
        col.addView(button("Copy: enable command", 0xFF455A64,
            v -> copy("enable command", TERMUX_CMD)));
        col.addView(button("Copy: Termux one-time setup", 0xFF455A64,
            v -> copy("Termux setup",
                "mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings")));
        col.addView(button("Copy: SSH server setup", 0xFF455A64,
            v -> copy("SSH setup",
                "pkg install -y openssh && passwd && whoami && sshd && echo 'sshd up on port 8022'")));
        col.addView(button("Open Wireless debugging (Android 11+)", 0xFF1565C0, v -> openFirst(WIRELESS)));
        col.addView(button("Open Developer options", 0xFF1565C0, v -> openFirst(DEV)));
        col.addView(button("Open Settings", 0xFF37474F, v -> openFirst(SETTINGS)));
        col.addView(button("Refresh status", 0xFF37474F, v -> refresh()));
        col.addView(button("Turn network ADB off", 0xFF6D4C41, v -> turnOff()));

        out = new TextView(this);
        out.setTextSize(16);
        out.setTextColor(Color.WHITE);
        out.setPadding(0, 24, 0, 0);
        out.setTextIsSelectable(true);
        col.addView(out);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        refresh();
    }

    private Button button(String text, int color, View.OnClickListener onClick) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(19);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(color);
        btn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 150);
        lp.topMargin = 22;
        btn.setLayoutParams(lp);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private void say(String s) { runOnUiThread(() -> out.setText(s)); }

    // ---- Run the enable script inside Termux (which may have root even when we don't). ----
    private static final String TERMUX_CMD =
        "su -c 'setprop service.adb.tcp.port 5555; setprop persist.adb.tcp.port 5555; " +
        "settings put global development_settings_enabled 1; settings put global adb_enabled 1; " +
        "stop adbd; start adbd; sleep 1; echo RESULT port=$(getprop service.adb.tcp.port) " +
        "adbd=$(getprop init.svc.adbd)' || echo 'NO ROOT FOR TERMUX - try: sshd, or Developer options'";

    private void runViaTermux() {
        // Termux's RUN_COMMAND is a dangerous permission; ask for it at runtime.
        try { requestPermissions(new String[]{"com.termux.permission.RUN_COMMAND"}, 1); } catch (Exception ignore) {}
        try {
            Intent it = new Intent();
            it.setClassName("com.termux", "com.termux.app.RunCommandService");
            it.setAction("com.termux.RUN_COMMAND");
            it.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
            it.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", TERMUX_CMD});
            it.putExtra("com.termux.RUN_COMMAND_BACKGROUND", false);
            it.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0");
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(it); else startService(it);
            say("Sent to Termux. Watch the Termux window:\n"
                + " - tap GRANT if a Superuser prompt appears,\n"
                + " - look for 'RESULT port=5555' (success) or 'NO ROOT FOR TERMUX'.\n\n"
                + "If nothing happened, Termux needs this ONE-TIME setup. Open Termux and run:\n"
                + "  mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings\n"
                + "then come back and tap this button again.\n\n" + statusText());
        } catch (Exception e) {
            say("Could not reach Termux: " + e + "\n\n"
                + "Open Termux yourself and paste:\n  " + TERMUX_CMD + "\n");
        }
    }

    private void copy(String label, String text) {
        try {
            android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
            say("Copied " + label + " to clipboard. Paste it into Termux:\n\n" + text);
        } catch (Exception e) { say("Copy failed: " + e + "\n\n" + text); }
    }

    private void openTermux() {
        try {
            Intent l = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (l != null) { startActivity(l); say("Opened Termux. Paste:\n  " + TERMUX_CMD); }
            else say("Termux is not installed. Get it from F-Droid or the toolkit page.");
        } catch (Exception e) { say("Could not open Termux: " + e); }
    }

    // ---- The auto path: try secure settings, then root. ----
    private void autoEnable() {
        say("Working...");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();

            // 1) Secure settings. Works on debuggable/userdebug builds and anywhere
            //    the app has been granted WRITE_SECURE_SETTINGS (e.g. via one adb command).
            String sec = trySecureSettings();
            sb.append(sec).append('\n');

            // 2) Root, trying every known su location.
            String root = tryRoot();
            sb.append(root).append('\n');

            boolean on = "1".equals(getprop("service.adb.tcp.port").trim())
                    || "5555".equals(getprop("service.adb.tcp.port").trim());
            if ("5555".equals(getprop("service.adb.tcp.port").trim())) {
                sb.insert(0, "NETWORK ADB IS ON (port 5555).\n\n");
            } else {
                sb.insert(0, "Could not switch it on automatically.\n"
                        + "This device blocks silent enabling (normal on non-rooted Android).\n"
                        + "Use the buttons below for the manual route for your Android version.\n\n");
            }
            sb.append('\n').append(statusText()).append('\n').append(addresses());
            say(sb.toString());
            runOnUiThread(this::refresh);
        }).start();
    }

    private String trySecureSettings() {
        ContentResolver cr = getContentResolver();
        StringBuilder sb = new StringBuilder("Secure-settings attempt:\n");
        sb.append("  development_settings_enabled: ").append(putGlobal(cr, "development_settings_enabled", 1)).append('\n');
        sb.append("  adb_enabled: ").append(putGlobal(cr, "adb_enabled", 1)).append('\n');
        if (Build.VERSION.SDK_INT >= 30)
            sb.append("  adb_wifi_enabled: ").append(putGlobal(cr, "adb_wifi_enabled", 1)).append('\n');
        return sb.toString();
    }

    private String putGlobal(ContentResolver cr, String key, int val) {
        try { Settings.Global.putInt(cr, key, val); return "set"; }
        catch (Exception e) { return "no permission"; }
    }

    private String tryRoot() {
        for (String su : SU_PATHS) {
            if (!"su".equals(su) && !new File(su).exists()) continue;
            try {
                Process p = Runtime.getRuntime().exec(su);
                DataOutputStream os = new DataOutputStream(p.getOutputStream());
                os.writeBytes(ENABLE_SCRIPT + "exit\n");
                os.flush();
                StringBuilder o = new StringBuilder();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line; while ((line = r.readLine()) != null) o.append(line).append('\n');
                int code = p.waitFor();
                if (code == 0 && o.toString().contains("port=5555"))
                    return "Root via " + su + ": SUCCESS\n" + o;
            } catch (Exception ignore) { /* try next path */ }
        }
        return "Root: not available to apps on this device.";
    }

    private void turnOff() {
        say("Working...");
        new Thread(() -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) putGlobal(getContentResolver(), "adb_wifi_enabled", 0);
            } catch (Exception ignore) {}
            for (String su : SU_PATHS) {
                if (!"su".equals(su) && !new File(su).exists()) continue;
                try {
                    Process p = Runtime.getRuntime().exec(su);
                    DataOutputStream os = new DataOutputStream(p.getOutputStream());
                    os.writeBytes("setprop service.adb.tcp.port -1\nstop adbd\nstart adbd\nexit\n");
                    os.flush(); p.waitFor(); break;
                } catch (Exception ignore) {}
            }
            say("Network ADB turned off (if it was on).\n\n" + statusText());
            runOnUiThread(this::refresh);
        }).start();
    }

    // ---- Settings navigation: lots of OEM/version targets, first that opens wins. ----
    private final Intent[] WIRELESS = {
        comp("com.android.settings", "com.android.settings.Settings$WirelessDebuggingActivity"),
        comp("com.android.settings", "com.android.settings.development.WirelessDebuggingActivity"),
        new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
    };
    private final Intent[] DEV = {
        new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        comp("com.android.settings", "com.android.settings.Settings$DevelopmentSettingsDashboardActivity"),
        comp("com.android.settings", "com.android.settings.DevelopmentSettings"),
        comp("com.android.settings", "com.android.settings.Settings$DevelopmentSettingsActivity"),
    };
    private final Intent[] SETTINGS = { new Intent(Settings.ACTION_SETTINGS) };

    private Intent comp(String pkg, String cls) {
        return new Intent().setClassName(pkg, cls);
    }

    private void openFirst(Intent[] tries) {
        // On a locked device, unlocking dev options first often lets these resolve.
        putGlobal(getContentResolver(), "development_settings_enabled", 1);
        for (Intent it : tries) {
            try { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it); return; }
            catch (Exception ignore) {}
        }
        say("Could not open that screen on this ROM.\n\n" + manualSteps());
    }

    // ---- Status + guidance ----
    private void refresh() { status.setText(statusText()); say(manualSteps() + "\n" + addresses()); }

    private String statusText() {
        ContentResolver cr = getContentResolver();
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")  "
            + Build.MANUFACTURER + " " + Build.MODEL + "\n"
            + "dev options: " + g(cr, "development_settings_enabled")
            + "   usb adb: " + g(cr, "adb_enabled")
            + (Build.VERSION.SDK_INT >= 30 ? "   wifi adb: " + g(cr, "adb_wifi_enabled") : "")
            + "\ntcp port: " + getprop("service.adb.tcp.port").trim()
            + "   adbd: " + getprop("init.svc.adbd").trim();
    }

    private String g(ContentResolver cr, String key) {
        try { return Settings.Global.getInt(cr, key) == 1 ? "ON" : "off"; }
        catch (Exception e) { return "?"; }
    }

    private String getprop(String key) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", key});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String v = r.readLine(); p.waitFor();
            return v == null ? "" : v;
        } catch (Exception e) { return ""; }
    }

    private String manualSteps() {
        if (Build.VERSION.SDK_INT >= 30) {
            return "MANUAL (Android 11+):\n"
                + "1. Tap 'Open Wireless debugging'. If it says dev options are locked,\n"
                + "   Open Settings > About phone > tap Build number 7 times, then come back.\n"
                + "2. Turn Wireless debugging ON.\n"
                + "3. Tap 'Pair device with pairing code' and tell me the IP:port and code.\n"
                + "   (On this version the port is random; I pair, then connect.)";
        }
        return "MANUAL (Android 10 and below):\n"
            + "1. Tap 'Open Developer options'. If locked, Open Settings > About > tap\n"
            + "   Build number 7 times, then come back.\n"
            + "2. Turn on USB debugging. If there is an 'ADB over network' / 'Wireless ADB'\n"
            + "   switch, turn it on too and tell me - then we're done over Wi-Fi.\n"
            + "3. If there is no network switch and no root, a computer must run\n"
            + "   'adb tcpip 5555' once over USB to make it wireless.";
    }

    private String addresses() {
        StringBuilder sb = new StringBuilder("\nWhen it's on, connect with:\n");
        boolean any = false;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        sb.append("  adb connect ").append(a.getHostAddress()).append(":5555   (")
                          .append(ni.getName()).append(")\n");
                        any = true;
                    }
                }
            }
        } catch (Exception ignore) {}
        if (!any) sb.append("  (no network address - connect Wi-Fi first)\n");
        return sb.toString();
    }
}
