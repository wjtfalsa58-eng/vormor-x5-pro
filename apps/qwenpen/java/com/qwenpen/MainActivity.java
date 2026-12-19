package com.qwenpen;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private TextView output, status, speedView;
    private EditText input;
    private Button send, voice, vision;
    private ScrollView scroll;
    private Spinner spinner;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean busy = false;
    private volatile boolean recording = false;
    private boolean streaming = false;
    private int streamStart = 0;
    private int lastDisplayLen = 0;
    private String lastClip = "";
    private double lastRms = 0;
    private double lastDurationSec = 0;

    private final List<String> modelPaths = new ArrayList<String>();
    private final List<String> modelNames = new ArrayList<String>();
    private String currentModel = null;

    private static final String SD = "/storage/0AF4-908D/";
    private static final String[] SEARCH_DIRS = { SD, "/sdcard/", "/data/local/tmp/" };
    private static final String WHISPER_BIN_SRC = "/data/local/tmp/whisper-cli";
    private static final String WHISPER_MODEL_BASE = "/data/local/tmp/ggml-base-q5_1.bin";
    private static final String WHISPER_MODEL_TINY = "/data/local/tmp/ggml-tiny-q5_1.bin";
    private static final int SAMPLE_RATE = 16000;
    private static final int MAX_RECORD_MS = 6000;
    private static final int REQ_IMAGE = 42;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        output = (TextView) findViewById(R.id.output);
        input = (EditText) findViewById(R.id.input);
        send = (Button) findViewById(R.id.send);
        voice = (Button) findViewById(R.id.voice);
        vision = (Button) findViewById(R.id.vision);
        status = (TextView) findViewById(R.id.status);
        speedView = (TextView) findViewById(R.id.speed);
        scroll = (ScrollView) findViewById(R.id.scroll);
        spinner = (Spinner) findViewById(R.id.modelSpinner);

        requestPerms();

        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String q = input.getText().toString().trim();
                if (q.length() == 0 || busy) return;
                input.setText("");
                ask(q);
            }
        });
        voice.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (busy || recording) return;
                startVoice();
            }
        });
        vision.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (busy) return;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                startActivityForResult(Intent.createChooser(i, "选择图片"), REQ_IMAGE);
            }
        });

        final String autoQ = getIntent() != null ? getIntent().getStringExtra("q") : null;
        final boolean autoVoice = getIntent() != null && getIntent().getBooleanExtra("voice", false);

        String shared = null;
        try {
            if (getIntent() != null && "android.intent.action.SEND".equals(getIntent().getAction())) {
                shared = getIntent().getStringExtra(Intent.EXTRA_TEXT);
            }
        } catch (Exception ignored) {}
        if (shared != null) shared = shared.trim();
        final String sharedText = shared;

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    cleanOldBinaries();
                    extractBinary("llama-cli");
                    extractBinary("llama-mtmd-cli");
                    scanModels();
                    ui.post(new Runnable() {
                        @Override public void run() {
                            setupSpinner();
                            if (sharedText != null && sharedText.length() > 0) {
                                append("\n[来自扫描/分享] " + sharedText + "\n");
                                ask(sharedText);
                            } else if (autoQ != null && autoQ.length() > 0) {
                                ask(autoQ);
                            } else if (autoVoice) {
                                startVoice();
                            }
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() { status.setText("初始化失败: " + e.getMessage()); }
                    });
                }
            }
        }).start();
    }

    private void setupSpinner() {
        if (modelNames.isEmpty()) {
            status.setText("未找到模型文件");
            return;
        }
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, modelNames);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(ad);
        try {
            String want = getIntent() != null ? getIntent().getStringExtra("model") : null;
            if (want != null && want.length() > 0) {
                for (int i = 0; i < modelPaths.size(); i++) {
                    if (modelPaths.get(i).toLowerCase().contains(want.toLowerCase())) {
                        final int idx = i;
                        spinner.post(new Runnable() {
                            @Override public void run() {
                                spinner.setSelection(idx);
                                currentModel = modelPaths.get(idx);
                            }
                        });
                        break;
                    }
                }
            }
        } catch (Exception ignored) {}
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                currentModel = modelPaths.get(pos);
                status.setText("模型: " + modelNames.get(pos));
                boolean isVision = currentModel.toLowerCase().contains("smolvlm");
                vision.setEnabled(isVision);
                vision.setAlpha(isVision ? 1f : 0.4f);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        status.setText("就绪 · " + modelNames.size() + " 个模型");
    }

    private void scanModels() {
        modelPaths.clear();
        modelNames.clear();
        // 动态识别所有外置存储卷（换卡后路径会变）
        List<String> dirs = new ArrayList<String>();
        dirs.add("/sdcard/");
        dirs.add("/data/local/tmp/");
        File storRoot = new File("/storage");
        File[] vols = storRoot.listFiles();
        if (vols != null) {
            for (File v : vols) {
                String n = v.getName();
                if (n.equals("emulated") || n.equals("self") || n.equals("sdcard0")) continue;
                dirs.add(v.getAbsolutePath() + "/");
            }
        }
        dirs.add("/storage/0AF4-908D/");
        for (String dir : dirs) {
            File d = new File(dir);
            File[] fs = d.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                String n = f.getName().toLowerCase();
                if (!n.endsWith(".gguf")) continue;
                if (n.contains("mmproj")) continue;
                if (f.length() < 50L * 1024 * 1024) continue;
                if (modelPaths.contains(f.getAbsolutePath())) continue;
                modelPaths.add(f.getAbsolutePath());
                String label = f.getName().replace(".gguf", "") + "  (" + (f.length() / (1024 * 1024)) + "MB)";
                modelNames.add(label);
            }
        }
        List<String> p2 = new ArrayList<String>();
        List<String> n2 = new ArrayList<String>();
        String[] prefs = { "qwen3-0.6b", "qwen3.5", "gemma", "qwen2.5-coder" };
        for (String pref : prefs) {
            for (int i = 0; i < modelNames.size(); i++) {
                if (modelNames.get(i).toLowerCase().contains(pref) && !p2.contains(modelPaths.get(i))) {
                    p2.add(modelPaths.get(i)); n2.add(modelNames.get(i));
                }
            }
        }
        for (int i = 0; i < modelNames.size(); i++) {
            if (!p2.contains(modelPaths.get(i))) { p2.add(modelPaths.get(i)); n2.add(modelNames.get(i)); }
        }
        modelPaths.clear(); modelPaths.addAll(p2);
        modelNames.clear(); modelNames.addAll(n2);
    }

    private void cleanOldBinaries() {
        File marker = new File(getFilesDir(), "bin.ver");
        String want = "v5-qwen35";
        try {
            if (marker.exists()) {
                BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(marker)));
                String got = br.readLine();
                br.close();
                if (want.equals(got)) return;
            }
            new File(getFilesDir(), "llama-cli").delete();
            new File(getFilesDir(), "llama-mtmd-cli").delete();
            new File(getFilesDir(), "whisper-cli").delete();
            OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(marker), "UTF-8");
            w.write(want); w.close();
        } catch (Exception ignored) {}
    }

    private File extractBinary(String name) throws Exception {
        File bin = new File(getFilesDir(), name);
        if (!(bin.exists() && bin.length() > 1000000)) {
            InputStream in = getAssets().open(name);
            FileOutputStream out = new FileOutputStream(bin);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close(); in.close();
        }
        bin.setExecutable(true, false);
        return bin;
    }

    private void requestPerms() {
        if (Build.VERSION.SDK_INT >= 23) {
            List<String> need = new ArrayList<String>();
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                need.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                need.add(Manifest.permission.RECORD_AUDIO);
            if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null) {
                    String t = cs.toString().trim();
                    if (t.length() > 0 && t.length() < 500 && !t.equals(lastClip) && input.getText().length() == 0) {
                        lastClip = t;
                        input.setText(t);
                        status.setText("已从剪贴板读取文字");
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            String path = copyToCache(u);
            if (path == null) { status.setText("读取图片失败"); return; }
            String q = input.getText().toString().trim();
            if (q.length() == 0) q = "描述这张图片的内容";
            input.setText("");
            askVision(path, q);
        }
    }

    private String copyToCache(Uri u) {
        try {
            InputStream in = getContentResolver().openInputStream(u);
            File f = new File(getCacheDir(), "picked.png");
            FileOutputStream out = new FileOutputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close(); in.close();
            return f.getAbsolutePath();
        } catch (Exception e) { return null; }
    }

    // ===== 看图 =====
    private void askVision(final String imagePath, final String question) {
        busy = true; send.setEnabled(false); streaming = false;
        final long t0 = System.currentTimeMillis();
        append("\n你（看图）：" + question + "\n\nQwen：");

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    File bin = new File(getFilesDir(), "llama-mtmd-cli");
                    String mmproj = null;
                    for (String p : modelPaths) {
                        String n = new File(p).getName();
                        String cand = new File(p).getParent() + "/mmproj-" + n;
                        if (new File(cand).exists()) { mmproj = cand; break; }
                    }
                    if (mmproj == null) {
                        // 尝试按文件名规则找
                        String base = new File(currentModel).getName().replace(".gguf", "");
                        String c1 = SD + "mmproj-" + base + ".gguf";
                        if (new File(c1).exists()) mmproj = c1;
                    }
                    if (mmproj == null) {
                        ui.post(new Runnable() { @Override public void run() {
                            append("[错误] 缺少视觉投影文件 mmproj\n"); finish(t0);
                        }});
                        return;
                    }
                    List<String> cmd = new ArrayList<String>();
                    cmd.add(bin.getAbsolutePath());
                    cmd.add("-m"); cmd.add(currentModel);
                    cmd.add("--mmproj"); cmd.add(mmproj);
                    cmd.add("--image"); cmd.add(imagePath);
                    cmd.add("-p"); cmd.add(question);
                    cmd.add("-n"); cmd.add("96");
                    cmd.add("-t"); cmd.add("4");
                    cmd.add("--no-mmap");

                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.directory(getFilesDir());
        pb.redirectErrorStream(true);
                    pb.environment().put("HOME", getFilesDir().getAbsolutePath());
                    Process p = pb.start();
                    BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) {
                        String t = line.trim();
                        if (t.length() == 0) continue;
                        if (t.startsWith("clip_") || t.startsWith("llama_") || t.startsWith("load:")
                                || t.startsWith("print_") || t.startsWith("common_") || t.startsWith("alloc_"))
                            continue;
                        sb.append(t).append('\n');
                        final String partial = sb.toString();
                        ui.post(new Runnable() { @Override public void run() { renderPartial(partial); } });
                    }
                    r.close(); p.waitFor();
                    final String full = sb.toString().trim();
                    ui.post(new Runnable() { @Override public void run() {
                        renderPartial(full.length() == 0 ? "[无输出] 可能因内存不足被系统终止，建议切换到 qwen3-0.6b（378 MB）" : full);
                        finish(t0);
                    }});
                } catch (final Exception e) {
                    ui.post(new Runnable() { @Override public void run() {
                        append("[出错] " + e.getMessage() + "\n"); finish(t0);
                    }});
                }
            }
        }).start();
    }

    // ===== 文字提问 =====
    private void ask(final String question) {
        if (currentModel == null && !modelPaths.isEmpty()) currentModel = modelPaths.get(0);
        if (currentModel == null) { status.setText("请先选择模型"); return; }
        busy = true; send.setEnabled(false); streaming = false;
        final long t0 = System.currentTimeMillis();
        append("\n你：" + question + "\n\nQwen：");

        new Thread(new Runnable() {
            @Override public void run() {
                try { streamInfer(question, t0); }
                catch (final Exception e) {
                    ui.post(new Runnable() { @Override public void run() {
                        append("[出错] " + e.getMessage() + "\n"); finish(t0);
                    }});
                }
            }
        }).start();
    }

    private void finish(long t0) {
        double secs = (System.currentTimeMillis() - t0) / 1000.0;
        double cps = secs > 0.1 ? lastDisplayLen / secs : 0;
        status.setText(String.format("完成 · 用时 %.1f 秒", secs));
        speedView.setText(String.format("输出速度：%.2f 字/秒（约 %.2f tok/s） · 共 %d 字", cps, cps, lastDisplayLen));
        busy = false; send.setEnabled(true); streaming = false;
    }

    private void renderPartial(final String raw) {
        if (!streaming) { streaming = true; streamStart = output.getText().length(); }
        final String OPEN_M = "<think>";
        final String CLOSE_M = "</think>";
        String clean = raw.replace("> EOF by user", "").replace("[end of text]", "");
        clean = clean.replaceAll("\\[\\s*Prompt:[^\\]]*\\]", "").replace("Exiting...", "");
        clean = clean.replaceAll("Loading model[^\\n]*", "");
        clean = clean.replaceAll("(?m)^[|\\/-]{2,}$", "");
        // 去掉 llama-cli 启动横幅与命令回显
        int echo = clean.lastIndexOf("\n> ");
        if (echo >= 0) {
            int nl = clean.indexOf('\n', echo + 1);
            clean = nl >= 0 ? clean.substring(nl + 1) : "";
        }
        StringBuilder scrub = new StringBuilder();
        for (String ln : clean.split("\n")) {
            String t = ln.trim();
            if (t.startsWith("build") || t.startsWith("model ") || t.startsWith("ftype")
                    || t.startsWith("modalities") || t.startsWith("using custom system prompt")
                    || t.startsWith("available commands") || t.startsWith("main:")
                    || t.startsWith("load_") || t.startsWith("llama_")
                    || t.startsWith("/") || t.contains("██") || t.contains("▀▀")) continue;
            scrub.append(ln).append("\n");
        }
        clean = scrub.toString();
        String think = "";
        String answer = clean;
        int closeIdx = clean.indexOf(CLOSE_M);
        if (closeIdx >= 0) {
            think = clean.substring(0, closeIdx);
            answer = clean.substring(closeIdx + CLOSE_M.length());
        } else {
            int sIdx = clean.indexOf("[Start thinking]");
            int eIdx = clean.indexOf("[End thinking]");
            if (sIdx >= 0) {
                if (eIdx > sIdx) {
                    think = clean.substring(sIdx + 16, eIdx);
                    answer = clean.substring(eIdx + 14);
                } else {
                    think = clean.substring(sIdx + 16);
                    answer = "";
                }
            }
        }
        think = think.replace(OPEN_M, "").replace("<|im_start|>", "").trim();
        answer = answer.trim();

        StringBuilder disp = new StringBuilder();
        if (think.length() > 0) disp.append("〔思考中〕\n").append(think);
        if (answer.length() > 0) {
            if (disp.length() > 0) disp.append("\n\n");
            disp.append("〔回答〕\n").append(answer);
        }
        CharSequence cur = output.getText();
        String head = cur.subSequence(0, Math.min(streamStart, cur.length())).toString();
        lastDisplayLen = disp.length();
        output.setText(head + disp.toString());
        scroll.post(new Runnable() { @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
    }

    private void freeMemoryBeforeRun() {
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            try {
                java.lang.reflect.Method m = android.app.ActivityManager.class.getMethod("killAllBackgroundProcesses");
                m.invoke(am);
            } catch (Throwable ignored) {}
            android.content.pm.PackageManager pm = getPackageManager();
            String self = getPackageName();
            for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai.packageName.equals(self)) continue;
                try { am.killBackgroundProcesses(ai.packageName); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private void streamInfer(String question, long t0) throws Exception {
        File bin = new File(getFilesDir(), "llama-cli");

        List<String> cmd = new ArrayList<String>();
        cmd.add(bin.getAbsolutePath());
        long msize = 0;
        try { msize = new File(currentModel).length(); } catch (Exception ignored) {}
        boolean big = msize > 450L * 1024 * 1024;
        long freeMemKb = 0;
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader("/proc/meminfo"));
            String ln;
            while ((ln = br.readLine()) != null) {
                if (ln.startsWith("MemAvailable:")) {
                    freeMemKb = Long.parseLong(ln.replaceAll("[^0-9]", ""));
                    break;
                }
            }
            br.close();
        } catch (Throwable ignored) {}
        long freeMemBytes = freeMemKb * 1024L;
        String runModel = currentModel;
        boolean onSd = currentModel.startsWith("/storage/") && !currentModel.startsWith("/storage/emulated");
        boolean forceDisk = false;
        try { forceDisk = getIntent() != null && getIntent().getBooleanExtra("forceDisk", false); } catch (Throwable ignored) {}
        boolean needDisk = forceDisk || (big && onSd && msize > (freeMemBytes - 160L * 1024 * 1024));
        if (needDisk) {
            File mdir = new File(getFilesDir(), "models");
            mdir.mkdirs();
            File local = new File(mdir, new File(currentModel).getName());
            long usable = 0;
            try { usable = getFilesDir().getUsableSpace(); } catch (Throwable ignored) {}
            if (local.exists() && local.length() == msize) {
                runModel = local.getAbsolutePath();
            } else if (usable > msize + 80L * 1024 * 1024) {
                ui.post(new Runnable() { @Override public void run() {
                    status.setText("内存不足，正在把模型搬到本地存储（之后可内存映射，慢但能跑完）…");
                    speedView.setText("复制中，约 40 秒");
                }});
                try {
                    java.io.FileOutputStream fo = new java.io.FileOutputStream(local);
                    java.io.FileInputStream fi = new java.io.FileInputStream(currentModel);
                    byte[] b = new byte[1048576];
                    int r;
                    while ((r = fi.read(b)) > 0) { fo.write(b, 0, r); }
                    fi.close(); fo.close();
                    if (local.length() == msize) runModel = local.getAbsolutePath();
                } catch (Exception ignored) {}
            }
        }
        cmd.add("-m"); cmd.add(runModel);
        cmd.add("-c"); cmd.add(big ? "448" : "512");
        cmd.add("-b"); cmd.add(big ? "32" : "64");
        cmd.add("-ub"); cmd.add(big ? "32" : "64");
        cmd.add("-t"); cmd.add("4");
        cmd.add("-n"); cmd.add("448");
        cmd.add("-sys"); cmd.add("你是一个乐于助人的中文助手，回答简洁准确。");
        cmd.add("-p"); cmd.add(question);
        cmd.add("-rea"); cmd.add("off");
        cmd.add("--no-display-prompt");
        if (!runModel.startsWith("/data/")) {
            cmd.add("-lm"); cmd.add("none");
        }
        cmd.add("-st");

        freeMemoryBeforeRun();
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(getFilesDir());
        pb.redirectErrorStream(true);
        pb.environment().put("HOME", getFilesDir().getAbsolutePath());
        Process p = pb.start();
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));

        StringBuilder sb = new StringBuilder();
        char[] buf = new char[256];
        int n;
        long lastPost = 0;
        while ((n = r.read(buf, 0, buf.length)) > 0) {
            for (int i = 0; i < n; i++) {
                char c = buf[i];
                if (c == '\r') continue;
                if (c == '.' && sb.length() == 0) continue;
                sb.append(c);
            }
            long now = System.currentTimeMillis();
            if (now - lastPost > 160) {
                lastPost = now;
                final String partial = sb.toString();
                final long elapsed = now - t0;
                ui.post(new Runnable() { @Override public void run() {
                    renderPartial(partial);
                    status.setText(String.format("生成中… %d 字 / %.1f 秒", lastDisplayLen, elapsed / 1000.0));
                    if (elapsed > 800 && lastDisplayLen > 0) {
                        speedView.setText(String.format("输出速度：%.2f 字/秒", lastDisplayLen * 1000.0 / elapsed));
                    }
                }});
            }
        }
        r.close(); p.waitFor();
        final String full = sb.toString().trim();
        ui.post(new Runnable() { @Override public void run() {
            renderPartial(full.length() == 0 ? "[无输出] 可能因内存不足被系统终止，建议切换到 qwen3-0.6b（378 MB）" : full);
            finish(t0);
        }});
    }

    // ===== 语音 =====
    private void startVoice() {
        recording = true; voice.setEnabled(false);
        status.setText("录音中… 请说话（最多 6 秒）");
        new Thread(new Runnable() {
            @Override public void run() {
                String text = null, err = null;
                try {
                    File wav = recordWav();
                    if (lastRms < 150) {
                        ui.post(new Runnable() { @Override public void run() {
                            recording = false; voice.setEnabled(true);
                            status.setText("没听到声音，请靠近点说");
                        }});
                        return;
                    }
                    ui.post(new Runnable() { @Override public void run() { status.setText("识别中…"); }});
                    text = transcribe(wav);
                } catch (Exception e) { err = e.getMessage(); }
                final String t = text, e = err;
                ui.post(new Runnable() {
                    @Override public void run() {
                        recording = false; voice.setEnabled(true);
                        if (e != null) { status.setText("录音失败: " + e); return; }
                        if (t == null || t.trim().length() == 0) { status.setText("没听清，请再说一次"); return; }
                        input.setText(t);
                        ask(t);
                    }
                });
            }
        }).start();
    }

    private File recordWav() throws Exception {
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf, SAMPLE_RATE * 2);
        AudioRecord ar = null;
        int[] sources = {MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.DEFAULT};
        for (int src : sources) {
            AudioRecord cand = new AudioRecord(src, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
            if (cand.getState() == AudioRecord.STATE_INITIALIZED) { ar = cand; break; }
            cand.release();
        }
        if (ar == null) throw new Exception("麦克风初始化失败");

        File wav = new File(getCacheDir(), "rec.wav");
        FileOutputStream fos = new FileOutputStream(wav);
        fos.write(new byte[44]);
        byte[] buf = new byte[4096];
        int total = 0, errors = 0;
        double sumsq = 0; long samples = 0;
        ar.startRecording();
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < MAX_RECORD_MS) {
            int n;
            try { n = ar.read(buf, 0, buf.length); }
            catch (Exception ex) {
                errors++;
                if (errors > 30) break;
                try { Thread.sleep(20); } catch (InterruptedException ignored) {}
                continue;
            }
            if (n > 0) {
                fos.write(buf, 0, n); total += n;
                for (int i = 0; i + 1 < n; i += 2) {
                    short s = (short) ((buf[i] & 0xff) | (buf[i+1] << 8));
                    sumsq += (double) s * s; samples++;
                }
            }
        }
        try { ar.stop(); } catch (Exception ignored) {}
        ar.release(); fos.close();
        lastDurationSec = samples / (double) SAMPLE_RATE;
        lastRms = samples > 0 ? Math.sqrt(sumsq / samples) : 0;
        if (total < SAMPLE_RATE) throw new Exception("麦克风没有数据");
        writeWavHeader(wav, total);
        return wav;
    }

    private void writeWavHeader(File f, int dataLen) throws Exception {
        RandomAccessFile raf = new RandomAccessFile(f, "rw");
        raf.seek(0);
        byte[] h = new byte[44];
        h[0]='R'; h[1]='I'; h[2]='F'; h[3]='F';
        putInt(h, 4, dataLen + 36);
        h[8]='W'; h[9]='A'; h[10]='V'; h[11]='E';
        h[12]='f'; h[13]='m'; h[14]='t'; h[15]=' ';
        putInt(h, 16, 16); putShort(h, 20, (short)1); putShort(h, 22, (short)1);
        putInt(h, 24, SAMPLE_RATE); putInt(h, 28, SAMPLE_RATE * 2);
        putShort(h, 32, (short)2); putShort(h, 34, (short)16);
        h[36]='d'; h[37]='a'; h[38]='t'; h[39]='a';
        putInt(h, 40, dataLen);
        raf.write(h); raf.close();
    }

    private void putInt(byte[] b, int o, int v) {
        b[o]=(byte)(v&0xff); b[o+1]=(byte)((v>>8)&0xff); b[o+2]=(byte)((v>>16)&0xff); b[o+3]=(byte)((v>>24)&0xff);
    }
    private void putShort(byte[] b, int o, short v) {
        b[o]=(byte)(v&0xff); b[o+1]=(byte)((v>>8)&0xff);
    }

    private static final String[] HALLUC = {
        "（字幕）", "(字幕)", "字幕由", "谢谢观看", "感谢观看", "请不吝点赞", "点赞订阅",
        "明镜与点点", "thanks for watching", "thank you for watching", "subtitles by", "amara.org"
    };

    private String sanitize(String s) {
        String t = s == null ? "" : s.trim();
        if (t.length() == 0) return "";
        String low = t.toLowerCase();
        for (String h : HALLUC) {
            if (t.length() < 40 && low.contains(h.toLowerCase())) return "";
        }
        // 只剩标点也丢弃
        String core = t.replaceAll("[\\p{Punct}\\s，。！？、；：“”‘’（）《》…—]", "");
        if (core.length() == 0) return "";
        return t;
    }

    private File ensureWhisperBin() throws Exception {
        File dst = new File(getFilesDir(), "whisper-cli");
        File src = new File(WHISPER_BIN_SRC);
        if (!dst.exists() || dst.length() < 1000000) {
            InputStream in = new FileInputStream(src);
            FileOutputStream out = new FileOutputStream(dst);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close(); in.close();
            dst.setExecutable(true, false);
        }
        return dst;
    }

    private String transcribe(File wav) throws Exception {
        List<String> cmd = new ArrayList<String>();
        cmd.add(ensureWhisperBin().getAbsolutePath());
        String[] wmCands = {
            "/storage/0AF4-908D/ggml-base-q5_1.bin",
            WHISPER_MODEL_BASE,
            WHISPER_MODEL_TINY
        };
        String wm = null;
        for (String cand : wmCands) { if (new File(cand).exists()) { wm = cand; break; } }
        if (wm == null) throw new Exception("找不到语音模型");
        cmd.add("-m"); cmd.add(wm);
        cmd.add("-f"); cmd.add(wav.getAbsolutePath());
        cmd.add("-l"); cmd.add("zh");
        cmd.add("-nt");
        cmd.add("-t"); cmd.add("4");
        cmd.add("-bo"); cmd.add("1");
        cmd.add("-bs"); cmd.add("1");
        int ac = (int) Math.ceil((lastDurationSec + 0.8) * 50.0);
        if (ac < 192) ac = 192;
        if (ac > 1500) ac = 1500;
        ac = ((ac + 31) / 32) * 32;
        cmd.add("-ac"); cmd.add(String.valueOf(ac));
        cmd.add("--prompt"); cmd.add("以下是普通话的句子，请用简体中文输出。");

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        final Process p = pb.start();
        final boolean[] done = {false};
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    for (int i = 0; i < 90; i++) {
                        Thread.sleep(500);
                        if (done[0]) return;
                    }
                    p.destroy();
                } catch (Exception ignored) {}
            }
        }).start();

        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) {
            String t = line.trim();
            if (t.length() == 0) continue;
            if (t.contains("failed to") || t.contains("Permission denied")) continue;
            if (t.startsWith("ggml_") || t.startsWith("whisper_") || t.startsWith("system_info")) continue;
            if (t.startsWith("main:") || t.startsWith("read_audio_data") || t.startsWith("load:")) continue;
            if (t.startsWith("clip_") || t.startsWith("print_") || t.startsWith("common_")) continue;
            if (t.contains("trying to")) continue;
            sb.append(t).append(' ');
        }
        r.close(); p.waitFor(); done[0] = true;
        return sanitize(sb.toString().trim());
    }

    private void append(final String s) {
        output.append(s);
        scroll.post(new Runnable() { @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
    }
}
