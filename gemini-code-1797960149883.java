package com.quest.cleaner;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class MainActivity extends AppCompatActivity {

    private TextView logText;
    private ScrollView scrollView;
    private Button runBtn;
    private boolean hasRoot = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);

        runBtn = new Button(this);
        runBtn.setText("RUN - Popros o root i wyczysc");
        runBtn.setTextSize(18);
        layout.addView(runBtn);

        scrollView = new ScrollView(this);
        logText = new TextView(this);
        logText.setText("Gotowy. Kliknij RUN, aby wywolac okno uprawnien root (su).\n\n");
        logText.setPadding(0, 30, 0, 0);
        logText.setTextSize(14);
        scrollView.addView(logText);
        layout.addView(scrollView);

        setContentView(layout);

        runBtn.setOnClickListener(v -> {
            runBtn.setEnabled(false);
            new Thread(this::runCleanupScript).start();
        });
    }

    private void appendLog(String text) {
        runOnUiThread(() -> {
            logText.append(text + "\n");
            scrollView.post(() -> scrollView.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

    private String runRaw(String[] argv) {
        StringBuilder output = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(argv);
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            BufferedReader errReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
            while ((line = errReader.readLine()) != null) {
                output.append("[ERR] ").append(line).append("\n");
            }
            int code = process.waitFor();
            if (code != 0 && output.length() == 0) {
                output.append("[EXIT ").append(code).append("]");
            }
        } catch (Exception e) {
            output.append("[EXCEPTION] ").append(e.getMessage());
        }
        return output.toString().trim();
    }

    private boolean requestRootAccess() {
        appendLog("Prosze o uprawnienia root (su -c id)...");
        String res = runRaw(new String[]{"su", "-c", "id"});
        appendLog(res.isEmpty() ? "[BRAK ODPOWIEDZI SU]" : res);
        return res.contains("uid=0");
    }

    private String execCommand(String cmd) {
        if (hasRoot) {
            return runRaw(new String[]{"su", "-c", cmd});
        }
        return runRaw(new String[]{"sh", "-c", cmd});
    }

    private void runCleanupScript() {
        appendLog("=== Rozpoczynam ===");

        hasRoot = requestRootAccess();
        if (!hasRoot) {
            appendLog("UWAGA: Brak przyznanego roota (su). Kolejne kroki moga zwrocic Permission denied.");
        } else {
            appendLog("Root przyznany (uid=0).");
        }

        appendLog("\n1. Usuwam pliki Tiramisu z /data/local/tmp...");
        appendLog(execCommand("rm -rf /data/local/tmp/.tiramisu /data/local/tmp/tiramisu /data/local/tmp/run-out.txt /data/local/tmp/.tcmd"));

        appendLog("\n2. Usuwam instalatory Tiramisu z /sdcard/Download...");
        appendLog(execCommand("find /sdcard/Download -iname 'tiramisu*' -exec rm -f {} \\;"));

        appendLog("\n3. Czyszcze dane aplikacji Gilla (com.playgilla.gilla)...");
        appendLog(execCommand("pm clear com.playgilla.gilla"));

        appendLog("\n4. Sprawdzam pakiety suki / kernelsu / magisk / tiramisu...");
        String packages = execCommand("pm list packages | grep -iE 'suki|kernelsu|magisk|tiramisu'");
        if (packages.isEmpty() || packages.startsWith("[ERR]") || packages.startsWith("[EXIT")) {
            appendLog(packages.isEmpty() ? "Brak znalezionych pakietow." : packages);
        } else {
            for (String line : packages.split("\n")) {
                if (line.startsWith("package:")) {
                    String pkg = line.replace("package:", "").trim();
                    appendLog("Usuwam pakiet: " + pkg);
                    appendLog(execCommand("pm uninstall " + pkg));
                }
            }
        }

        appendLog("\n===== WERYFIKACJA =====");
        appendLog("su: " + runRaw(new String[]{"sh", "-c", "su -c id"}));
        appendLog("verified boot state: " + execCommand("getprop ro.boot.verifiedbootstate"));
        appendLog("build tags: " + execCommand("getprop ro.build.tags"));
        appendLog("\n=== ZROBIONE. Wylacz i wlacz ponownie gogle! ===");

        runOnUiThread(() -> runBtn.setEnabled(true));
    }
}