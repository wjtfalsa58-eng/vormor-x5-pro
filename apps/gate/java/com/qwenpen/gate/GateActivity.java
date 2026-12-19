package com.qwenpen.gate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class GateActivity extends Activity {

    private static final String PEN = "com.jxw.launcher/com.jxw.scanpen.a19.ui.ScanPenActivity";
    private static final String AI  = "amirz.rootless.nexuslauncher/com.google.android.apps.nexuslauncher.NexusLauncherActivity";

    private SharedPreferences sp;
    private final StringBuilder input = new StringBuilder();
    private TextView dots;
    private TextView hint;
    private boolean locked = false;
    private final android.os.Handler ticker = new android.os.Handler();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        sp = getSharedPreferences("gate", MODE_PRIVATE);
        ensureDefaults();
        buildUi();
    }

    private void ensureDefaults() {
        SharedPreferences.Editor e = sp.edit();
        if (!sp.contains("pin_pen"))   e.putString("pin_pen", "111111");
        if (!sp.contains("pin_ai"))    e.putString("pin_ai", "222222");
        if (!sp.contains("pin_admin")) e.putString("pin_admin", "0000");
        e.apply();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#05080C"));
        root.setGravity(Gravity.CENTER);
        root.setPadding(20, 2, 20, 2);

        dots = new TextView(this);
        dots.setTextColor(Color.parseColor("#58A6FF"));
        dots.setTextSize(20);
        dots.setTypeface(Typeface.MONOSPACE);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, 0, 0, 4);
        root.addView(dots);

        hint = new TextView(this);
        hint.setText("请输入密码");
        hint.setTextColor(Color.parseColor("#7D8590"));
        hint.setTextSize(13);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, 6);
        root.addView(hint);

        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        root.addView(pad);

        String[][] rows = {
            {"1","2","3"},
            {"4","5","6"},
            {"7","8","9"},
            {"清除","0","确定"}
        };
        for (String[] row : rows) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER);
            for (String label : row) {
                Button btn = new Button(this);
                btn.setText(label);
                btn.setTextSize(17);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 60, 1f);
                lp.setMargins(6, 4, 6, 4);
                btn.setLayoutParams(lp);
                if (label.equals("确定")) btn.setTextColor(Color.parseColor("#3FB950"));
                else if (label.equals("清除")) btn.setTextColor(Color.parseColor("#F85149"));
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { onKey(label); }
                });
                r.addView(btn);
            }
            pad.addView(r);
        }

        setContentView(root);
        renderDots();
    }

    private void renderDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) sb.append("● ");
        dots.setText(sb.toString());
    }

    private void onKey(String k) {
        if (locked) return;
        if (k.equals("清除")) {
            input.setLength(0);
            renderDots();
            hint.setText("请输入密码");
            hint.setTextColor(Color.parseColor("#7D8590"));
            return;
        }
        if (k.equals("确定")) { submit(); return; }
        if (input.length() < 10) {
            input.append(k);
            renderDots();
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v != null) v.vibrate(25);
            } catch (Throwable ignored) {}
            if (input.length() >= 4) {
                hint.setText("已输入 " + input.length() + " 位，点「确定」");
                hint.setTextColor(Color.parseColor("#7D8590"));
            }
            String pin = input.toString();
            if (pin.equals(sp.getString("pin_pen", "111111"))
                    || pin.equals(sp.getString("pin_ai", "222222"))
                    || pin.equals(sp.getString("pin_admin", "0000"))) {
                submit();
            }
        }
    }

    private void submit() {
        String pin = input.toString();
        if (pin.length() == 0) return;
        if (pin.equals(sp.getString("pin_pen", "111111"))) {
            launch(PEN, "点读笔系统", "com.jxw.launcher");
        } else if (pin.equals(sp.getString("pin_ai", "222222"))) {
            launch(AI, "AI 系统", null);
        } else if (pin.equals(sp.getString("pin_admin", "0000"))) {
            input.setLength(0);
            renderDots();
            openSettings();
        } else {
            int fails = sp.getInt("fails", 0) + 1;
            input.setLength(0);
            renderDots();
            if (fails >= 3) {
                sp.edit().putInt("fails", 0)
                         .putLong("lock_until", System.currentTimeMillis() + 60000L).apply();
                locked = true;
                startCountdown();
            } else {
                sp.edit().putInt("fails", fails).apply();
                hint.setText("密码错误（还可尝试 " + (3 - fails) + " 次）");
                hint.setTextColor(Color.parseColor("#F85149"));
            }
        }
    }

    private void launch(final String component, final String name, final String stopPkg) {
        sp.edit().putInt("fails", 0).remove("lock_until").apply();
        hint.setText("正在启动…");
        hint.setTextColor(Color.parseColor("#3FB950"));
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    String cmdLine = (stopPkg != null ? "am force-stop " + stopPkg + "; " : "")
                            + "am start -n " + component;
                    Process p = Runtime.getRuntime().exec(new String[]{
                        "su", "-c", cmdLine
                    });
                    ok = (p.waitFor() == 0);
                } catch (Throwable ignored) {}
                final boolean success = ok;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!success) {
                            hint.setText("启动失败");
                            hint.setTextColor(Color.parseColor("#F85149"));
                        } else {
                            sp.edit().putString("last_profile", name).apply();
                            finish();
                        }
                    }
                });
            }
        }).start();
    }

    private void openSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(30, 20, 30, 10);

        final EditText e1 = addField(box, "点读笔系统密码", sp.getString("pin_pen", "111111"));
        final EditText e2 = addField(box, "AI 系统密码", sp.getString("pin_ai", "222222"));
        final EditText e3 = addField(box, "管理密码", sp.getString("pin_admin", "0000"));

        new AlertDialog.Builder(this)
            .setTitle("修改密码")
            .setView(box)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String a = e1.getText().toString().trim();
                    String c = e2.getText().toString().trim();
                    String m = e3.getText().toString().trim();
                    if (a.length() < 4 || c.length() < 4 || m.length() < 4) {
                        Toast.makeText(GateActivity.this, "密码至少 4 位", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (a.equals(c) || a.equals(m) || c.equals(m)) {
                        Toast.makeText(GateActivity.this, "三个密码不能相同", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sp.edit().putString("pin_pen", a).putString("pin_ai", c)
                        .putString("pin_admin", m).apply();
                    hint.setText("密码已更新");
                    hint.setTextColor(Color.parseColor("#3FB950"));
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private EditText addField(LinearLayout parent, String label, String value) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.parseColor("#E6EDF3"));
        t.setTextSize(13);
        t.setPadding(0, 10, 0, 2);
        parent.addView(t);
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(16);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        parent.addView(e);
        return e;
    }

    @Override
    protected void onResume() {
        super.onResume();
        input.setLength(0);
        if (dots != null) renderDots();
        long until = sp.getLong("lock_until", 0);
        if (until > System.currentTimeMillis()) {
            locked = true;
            startCountdown();
        } else {
            locked = false;
            if (hint != null) {
                hint.setText("请输入密码");
                hint.setTextColor(Color.parseColor("#7D8590"));
            }
        }
    }

    private void startCountdown() {
        ticker.removeCallbacksAndMessages(null);
        ticker.post(new Runnable() {
            @Override public void run() {
                long left = sp.getLong("lock_until", 0) - System.currentTimeMillis();
                if (left > 0) {
                    hint.setText("密码错误次数过多，" + ((left + 999) / 1000) + " 秒后重试");
                    hint.setTextColor(Color.parseColor("#F85149"));
                    ticker.postDelayed(this, 500);
                } else {
                    locked = false;
                    input.setLength(0);
                    renderDots();
                    hint.setText("请输入密码");
                    hint.setTextColor(Color.parseColor("#7D8590"));
                }
            }
        });
    }

    @Override
    public boolean onKeyDown(int code, android.view.KeyEvent e) {
        if (code >= android.view.KeyEvent.KEYCODE_0 && code <= android.view.KeyEvent.KEYCODE_9) {
            onKey(String.valueOf(code - android.view.KeyEvent.KEYCODE_0));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_DEL) { onKey("清除"); return true; }
        if (code == android.view.KeyEvent.KEYCODE_ENTER
                || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) { onKey("确定"); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    public void onBackPressed() { }
}