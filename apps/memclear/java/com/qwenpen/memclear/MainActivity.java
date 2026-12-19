package com.qwenpen.memclear;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {

    private TextView stats, result;
    private Button clean, cleanAndOpen;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private long lastAvail = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        stats = (TextView) findViewById(R.id.stats);
        result = (TextView) findViewById(R.id.result);
        clean = (Button) findViewById(R.id.clean);
        cleanAndOpen = (Button) findViewById(R.id.cleanAndOpen);

        clean.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doClean(false); }
        });
        cleanAndOpen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doClean(true); }
        });

        refresh(-1);

        if (getIntent() != null && getIntent().getBooleanExtra("clean", false)) {
            ui.postDelayed(new Runnable() {
                @Override public void run() { doClean(false); }
            }, 500);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lastAvail < 0) refresh(-1);
    }

    private ActivityManager.MemoryInfo readMem() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi;
    }

    private void refresh(final long freedBytes) {
        ActivityManager.MemoryInfo mi = readMem();
        long total = mi.totalMem;
        long avail = mi.availMem;
        long used = total - avail;
        int pct = total > 0 ? (int) (used * 100 / total) : 0;

        StringBuilder sb = new StringBuilder();
        sb.append("总内存：  ").append(mb(total)).append('\n');
        sb.append("已用：    ").append(mb(used)).append("  (").append(pct).append("%)\n");
        sb.append("可用：    ").append(mb(avail)).append('\n');
        sb.append("低内存阈值：").append(mb(mi.threshold));
        stats.setText(sb.toString());

        if (freedBytes >= 0) {
            result.setText("清理完成，释放 " + mb(freedBytes) + "\n现在可用 " + mb(avail));
        }
    }

    private String mb(long b) {
        if (b <= 0) return "0 MB";
        long m = b / (1024 * 1024);
        if (m >= 1024) return String.format("%.2f GB", m / 1024.0);
        return m + " MB";
    }

    private void doClean(final boolean thenOpen) {
        long before = readMem().availMem;
        clean.setEnabled(false);
        cleanAndOpen.setEnabled(false);
        result.setText("正在清理…");

        new Thread(new Runnable() {
            @Override public void run() {
                killOthers();
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                final long after = readMem().availMem;
                final long freed = after - before;
                ui.post(new Runnable() {
                    @Override public void run() {
                        clean.setEnabled(true);
                        cleanAndOpen.setEnabled(true);
                        refresh(Math.max(0, freed));
                        if (thenOpen) {
                            try {
                                Intent i = getPackageManager().getLaunchIntentForPackage("com.qwenpen");
                                if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
                            } catch (Exception ignored) {}
                        }
                    }
                });
            }
        }).start();
    }

    private void killOthers() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);

        // 优先调用系统隐藏方法：杀掉所有后台进程
        try {
            java.lang.reflect.Method m = ActivityManager.class.getMethod("killAllBackgroundProcesses");
            m.invoke(am);
        } catch (Throwable ignored) {}

        // 兜底：逐个应用清理后台进程
        try {
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            String self = getPackageName();
            for (ApplicationInfo ai : apps) {
                if (ai.packageName.equals(self)) continue;
                try { am.killBackgroundProcesses(ai.packageName); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}

        // 回收自身
        System.gc();
    }
}
