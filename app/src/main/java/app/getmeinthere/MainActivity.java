package app.getmeinthere;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class MainActivity extends Activity {
    private TextView out;

    private static final String ON =
        "setprop service.adb.tcp.port 5555\n" +
        "setprop persist.adb.tcp.port 5555\n" +
        "settings put global development_settings_enabled 1\n" +
        "settings put global adb_enabled 1\n" +
        "stop adbd\n" +
        "start adbd\n" +
        "sleep 1\n" +
        "echo port=$(getprop service.adb.tcp.port) adbd=$(getprop init.svc.adbd)\n";

    private static final String OFF =
        "setprop service.adb.tcp.port -1\n" +
        "setprop persist.adb.tcp.port ''\n" +
        "stop adbd\n" +
        "start adbd\n" +
        "echo network ADB off\n";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(40, 40, 40, 40);

        TextView title = new TextView(this);
        title.setText("Get Me In There");
        title.setTextSize(30);
        title.setTextColor(Color.WHITE);
        col.addView(title);

        Button on = big("TURN ON NETWORK ADB (5555)", 0xFF1E8E3E);
        on.setOnClickListener(v -> runRoot(ON));
        col.addView(on);

        Button off = big("Turn off", 0xFF555555);
        off.setOnClickListener(v -> runRoot(OFF));
        col.addView(off);

        Button dev = big("Open Developer options", 0xFF1565C0);
        dev.setOnClickListener(v -> openDev());
        col.addView(dev);

        Button settings = big("Open Settings", 0xFF1565C0);
        settings.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception e) { say("Could not open Settings: " + e); }
        });
        col.addView(settings);

        out = new TextView(this);
        out.setTextSize(18);
        out.setTextColor(Color.WHITE);
        out.setPadding(0, 30, 0, 0);
        col.addView(out);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        say(addresses());
    }

    private Button big(String text, int color) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(22);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(color);
        btn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 170);
        lp.topMargin = 30;
        btn.setLayoutParams(lp);
        return btn;
    }

    private void say(String s) { runOnUiThread(() -> out.setText(s)); }

    // Try, in order: unlock dev options via secure settings (needs permission, usually fails),
    // then every known way to open the Developer options screen on these head-unit ROMs.
    private void openDev() {
        StringBuilder log = new StringBuilder();
        try {
            Settings.Global.putInt(getContentResolver(), "development_settings_enabled", 1);
            log.append("Unlocked developer options via settings.\n");
        } catch (Exception e) {
            log.append("Could not auto-unlock (no permission): will just try to open the screen.\n");
        }
        Intent[] tries = new Intent[] {
            new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            new Intent().setClassName("com.android.settings",
                "com.android.settings.Settings$DevelopmentSettingsDashboardActivity"),
            new Intent().setClassName("com.android.settings",
                "com.android.settings.DevelopmentSettings"),
            new Intent().setClassName("com.android.settings",
                "com.android.settings.Settings$DevelopmentSettingsActivity"),
        };
        for (Intent it : tries) {
            try {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(it);
                return;
            } catch (Exception e) {
                log.append("x ").append(it.getComponent() == null
                    ? it.getAction() : it.getComponent().getShortClassName())
                   .append('\n');
            }
        }
        log.append("\nNone opened. Use the Open Settings button, then go to\n")
           .append("System > About > tap Build number 7 times to unlock it.\n\n")
           .append(addresses());
        say(log.toString());
    }

    private void runRoot(String script) {
        say("Asking for root... tap GRANT if a prompt appears.");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                Process p = Runtime.getRuntime().exec("su");
                DataOutputStream os = new DataOutputStream(p.getOutputStream());
                os.writeBytes(script + "exit\n");
                os.flush();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                BufferedReader e = new BufferedReader(new InputStreamReader(p.getErrorStream()));
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
                while ((line = e.readLine()) != null) sb.append("! ").append(line).append('\n');
                int code = p.waitFor();
                sb.insert(0, code == 0 ? "DONE.\n" : "Root command failed (code " + code + ").\n");
            } catch (Exception ex) {
                sb.append("No root (su) available: ").append(ex.getMessage()).append('\n');
            }
            sb.append('\n').append(addresses());
            say(sb.toString());
        }).start();
    }

    private String addresses() {
        StringBuilder sb = new StringBuilder("Connect with:\n");
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        sb.append("  adb connect ").append(a.getHostAddress()).append(":5555   (")
                          .append(ni.getName()).append(")\n");
                    }
                }
            }
        } catch (Exception e) { sb.append("  (could not read addresses)\n"); }
        return sb.toString();
    }
}
