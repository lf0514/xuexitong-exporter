package com.myexample.webtoapk;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 原生设置页：蓝白卡片风格，不依赖 WebView。
 * 通用（首页/缓存/退出登录）、外部链接浏览器、检查更新（GitHub Releases）、关于与隐私。
 */
public class SettingsActivity extends AppCompatActivity {

    public static final String EXTRA_HOME_URL = "home_url";
    public static final String EXTRA_ACTION = "action";
    public static final String ACTION_CLEAR_COOKIES = "clear_cookies";

    private static final String EXTERNAL_BROWSER_PREFS = "xxt_external_browser";
    private static final String EXTERNAL_BROWSER_KEY = "package";
    private static final String EXTERNAL_BROWSER_SYSTEM = "__system__";
    private static final String GITHUB_REPO = "lf0514/xuexitong-exporter";
    private static final String RELEASES_LATEST = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";
    private static final String[] VERSION_JSON_URLS = new String[]{
            "https://cdn.jsdelivr.net/gh/lf0514/xuexitong-exporter@main/version.json",
            "https://fastly.jsdelivr.net/gh/lf0514/xuexitong-exporter@main/version.json",
            "https://raw.githubusercontent.com/lf0514/xuexitong-exporter/main/version.json",
            "https://github.com/lf0514/xuexitong-exporter/raw/main/version.json"
    };
    private static final String DOWNLOAD_SUBDIR = "updates";
    private static final String DOWNLOAD_NAME = "xxt-update.apk";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private String homeUrl = "https://i.chaoxing.com/";
    private String versionName = "";
    private long versionCode = 0;

    private int cBg, cCard, cText, cSub, cAccent, cDivider, cChip;

    private TextView updateStatus;
    private TextView downloadBtn;
    private boolean checking = false;
    private String pendingDownloadUrl = "";
    private String pendingApkCdn = "";
    private volatile boolean downloading = false;
    private boolean useBrowserFallback = false;
    private String pendingPageUrl = "";
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String extra = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_HOME_URL);
        if (extra != null && !extra.isEmpty()) homeUrl = extra;

        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            versionName = info.versionName == null ? "" : info.versionName;
            versionCode = info.getLongVersionCode();
        } catch (Exception ignored) { }

        cBg = color(R.color.settingsBg);
        cCard = color(R.color.settingsCard);
        cText = color(R.color.settingsText);
        cSub = color(R.color.settingsSubtext);
        cAccent = color(R.color.settingsAccent);
        cDivider = color(R.color.settingsDivider);
        cChip = color(R.color.settingsChip);

        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cCard);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(cBg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        root.addView(buildHeader());

        // ---------------- 通用 ----------------
        root.addView(sectionLabel("通用"));
        LinearLayout generalCard = card();
        generalCard.addView(row("首页地址", homeUrl, null));
        generalCard.addView(divider());
        generalCard.addView(row("清除网页缓存", "清理网页缓存文件，不影响登录状态", () -> {
            clearWebCache();
            toast("缓存已清除");
        }));
        generalCard.addView(divider());
        final boolean[] armed = {false};
        View logoutRow = row("退出登录（清除 Cookie）", "清空本机保存的学习通登录状态，回到登录页", () -> {
            if (!armed[0]) {
                armed[0] = true;
                Toast.makeText(this, "再点一次确认退出登录", Toast.LENGTH_SHORT).show();
                ui.postDelayed(() -> armed[0] = false, 3000);
                return;
            }
            try {
                android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                cm.removeAllCookies(null);
                cm.flush();
            } catch (Exception ignored) { }
            toast("已退出登录，正在回到登录页");
            Intent data = new Intent();
            data.putExtra(EXTRA_ACTION, ACTION_CLEAR_COOKIES);
            setResult(RESULT_OK, data);
            finish();
        });
        generalCard.addView(logoutRow);
        root.addView(generalCard);

        // ---------------- 外部链接浏览器 ----------------
        root.addView(sectionLabel("外部链接浏览器"));
        LinearLayout browserCard = card();
        TextView browserTip = new TextView(this);
        browserTip.setText("点 App 内打开外部网站时用哪个浏览器。选择后直接打开，不弹系统选择框；也可以留在 App 内自己选。");
        browserTip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        browserTip.setTextColor(cSub);
        browserTip.setLineSpacing(dp(2), 1f);
        browserTip.setPadding(dp(16), dp(14), dp(16), dp(6));
        browserCard.addView(browserTip);
        browserCard.addView(buildBrowserChoices());
        root.addView(browserCard);

        // ---------------- 更新 ----------------
        root.addView(sectionLabel("更新"));
        LinearLayout updateCard = card();
        updateCard.addView(row("检查更新", "当前版本 v" + versionName + "（" + versionCode + "）· 来源 GitHub Releases", this::checkForUpdate));
        updateStatus = new TextView(this);
        updateStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        updateStatus.setTextColor(cSub);
        updateStatus.setLineSpacing(dp(2), 1f);
        updateStatus.setPadding(dp(16), dp(2), dp(16), dp(12));
        updateStatus.setVisibility(View.GONE);
        updateCard.addView(updateStatus);

        downloadBtn = new TextView(this);
        downloadBtn.setText("下载并安装新版本");
        downloadBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        downloadBtn.setTypeface(Typeface.DEFAULT_BOLD);
        downloadBtn.setTextColor(0xFFFFFFFF);
        downloadBtn.setGravity(Gravity.CENTER);
        downloadBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(cAccent);
        btnBg.setCornerRadius(dp(14));
        downloadBtn.setBackground(btnBg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.setMargins(dp(16), 0, dp(16), dp(14));
        downloadBtn.setLayoutParams(dlp);
        downloadBtn.setVisibility(View.GONE);
        downloadBtn.setOnClickListener(v -> {
            if (useBrowserFallback || (pendingDownloadUrl.isEmpty() && pendingApkCdn.isEmpty())) {
                String target = !pendingDownloadUrl.isEmpty() ? pendingDownloadUrl : pendingPageUrl;
                if (!target.isEmpty()) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
                    } catch (Exception ignored) { }
                }
                return;
            }
            startDownload();
        });
        updateCard.addView(downloadBtn);
        root.addView(updateCard);

        // ---------------- 关于 ----------------
        root.addView(sectionLabel("关于与隐私"));
        LinearLayout aboutCard = card();
        aboutCard.addView(row("学习通整理助手", "版本 v" + versionName + "（versionCode " + versionCode + "）", null));
        aboutCard.addView(divider());
        TextView privacy = new TextView(this);
        privacy.setText("只整理你有权查看的课程资料：不刷课、不替考、不自动提交，不上传登录态。\nAI 补全的请求只直达你在设置里填写的那家服务商，不经过任何中间服务器。\n本程序按 GPL-3.0 发布，内核来自开源项目 chaoxing-question-exporter。");
        privacy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        privacy.setTextColor(cSub);
        privacy.setLineSpacing(dp(3), 1f);
        privacy.setPadding(dp(16), dp(14), dp(16), dp(16));
        aboutCard.addView(privacy);
        root.addView(aboutCard);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    // ---------------------------------------------------------------- UI building

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable hbg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{cAccent, color(R.color.colorAccent)});
        hbg.setCornerRadius(dp(20));
        header.setBackground(hbg);
        header.setElevation(dp(2));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.setMargins(0, dp(4), 0, dp(6));
        header.setLayoutParams(hlp);

        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        back.setTextColor(0xFFFFFFFF);
        back.setGravity(Gravity.CENTER);
        int size = dp(38);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(size, size);
        back.setLayoutParams(blp);
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(0x33FFFFFF);
        bb.setCornerRadius(dp(19));
        back.setBackground(bb);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> finish());
        header.addView(back);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(dp(14), 0, 0, 0);
        titles.setLayoutParams(tlp);

        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFFFFFFF);
        titles.addView(title);

        TextView sub = new TextView(this);
        sub.setText("学习通整理助手 · v" + versionName);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setTextColor(0xE6FFFFFF);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, dp(2), 0, 0);
        sub.setLayoutParams(slp);
        titles.addView(sub);
        header.addView(titles);
        return header;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(cSub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(16), dp(4), dp(8));
        tv.setLayoutParams(lp);
        return tv;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cCard);
        bg.setCornerRadius(dp(18));
        c.setBackground(bg);
        c.setElevation(dp(1));
        c.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        c.setLayoutParams(lp);
        return c;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(cDivider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(16), 0, dp(16), 0);
        v.setLayoutParams(lp);
        return v;
    }

    private View row(String title, String subtitle, Runnable onClick) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        texts.setLayoutParams(tlp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTextColor(cText);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setTextColor(cSub);
            s.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.setMargins(0, dp(3), 0, 0);
            s.setLayoutParams(slp);
            texts.addView(s);
        }
        wrap.addView(texts);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        arrow.setTextColor(cSub);
        arrow.setPadding(dp(8), 0, 0, 0);
        wrap.addView(arrow);

        if (onClick != null) {
            wrap.setClickable(true);
            wrap.setFocusable(true);
            wrap.setOnClickListener(v -> onClick.run());
        } else {
            arrow.setVisibility(View.INVISIBLE);
        }
        return wrap;
    }

    private View buildBrowserChoices() {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        group.setPadding(dp(8), dp(4), dp(8), dp(10));

        SharedPreferences prefs = getSharedPreferences(EXTERNAL_BROWSER_PREFS, MODE_PRIVATE);
        String current = prefs.getString(EXTERNAL_BROWSER_KEY, "");
        if (current == null) current = "";

        String[] values = new String[]{ "", EXTERNAL_BROWSER_SYSTEM };
        List<String> labels = new ArrayList<>();
        labels.add("点外部链接时再选（推荐）");
        labels.add("跟随系统默认浏览器");

        String defaultPkg = "";
        Map<String, String> browsers = installedBrowsers();
        for (Map.Entry<String, String> e : browsers.entrySet()) {
            if (e.getKey().equals(defaultPkg)) continue;
            labels.add(e.getValue());
        }
        // Rebuild values to match the exact order of labels/browsers.
        List<String> valueList = new ArrayList<>();
        valueList.add("");
        valueList.add(EXTERNAL_BROWSER_SYSTEM);
        valueList.addAll(browsers.keySet());

        if (!valueList.contains(current)) {
            current = "";
        }

        RadioGroup.LayoutParams rlp = new RadioGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        for (int i = 0; i < valueList.size(); i++) {
            String val = valueList.get(i);
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setTag(val);
            rb.setText(labels.get(i));
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            rb.setTextColor(cText);
            rb.setPadding(dp(8), dp(10), dp(8), dp(10));
            rb.setButtonTintList(ColorStateList.valueOf(cAccent));
            rb.setChecked(val.equals(current));
            group.addView(rb, rlp);
        }

        group.setOnCheckedChangeListener((g, checkedId) -> {
            View v = g.findViewById(checkedId);
            if (v == null || v.getTag() == null) return;
            String value = String.valueOf(v.getTag());
            saveBrowserChoice(value);
        });
        return group;
    }

    private void saveBrowserChoice(String value) {
        SharedPreferences prefs = getSharedPreferences(EXTERNAL_BROWSER_PREFS, MODE_PRIVATE);
        if (value == null || value.isEmpty()) {
            prefs.edit().remove(EXTERNAL_BROWSER_KEY).apply();
        } else {
            prefs.edit().putString(EXTERNAL_BROWSER_KEY, value).apply();
        }
    }

    private Map<String, String> installedBrowsers() {
        Map<String, String> seen = new LinkedHashMap<>();
        try {
            PackageManager pm = getPackageManager();
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"));
            List<ResolveInfo> resolved = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL);
            ResolveInfo defaultInfo = pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY);
            String defaultPkg = (defaultInfo != null && defaultInfo.activityInfo != null)
                ? defaultInfo.activityInfo.packageName : "";
            Map<String, String> all = new LinkedHashMap<>();
            for (ResolveInfo info : resolved) {
                if (info == null || info.activityInfo == null) continue;
                String pkg = info.activityInfo.packageName;
                if (pkg == null || pkg.isEmpty() || pkg.equals(getPackageName()) || all.containsKey(pkg)) continue;
                String label;
                try {
                    CharSequence cs = info.loadLabel(pm);
                    label = cs == null ? pkg : cs.toString();
                } catch (Exception e) {
                    label = pkg;
                }
                all.put(pkg, label);
            }
            List<Map.Entry<String, String>> entries = new ArrayList<>(all.entrySet());
            entries.sort((a, b) -> {
                boolean ad = a.getKey().equals(defaultPkg);
                boolean bd = b.getKey().equals(defaultPkg);
                if (ad != bd) return ad ? -1 : 1;
                return a.getValue().compareToIgnoreCase(b.getValue());
            });
            for (Map.Entry<String, String> e : entries) {
                seen.put(e.getKey(), e.getValue() + (e.getKey().equals(defaultPkg) ? "（系统默认）" : ""));
            }
        } catch (Exception ignored) { }
        return seen;
    }

    private void clearWebCache() {
        try {
            File cache = getCacheDir();
            deleteChildren(cache);
        } catch (Exception ignored) { }
    }

    private void deleteChildren(File dir) {
        if (dir == null) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                deleteChildren(f);
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            } else {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    // ---------------------------------------------------------------- update check

    /* 多个镜像同时查 version.json，先返回的赢，4.5 秒内没结果就换兜底。 */
    private static final String[] VERSION_URLS = new String[]{
        "https://cdn.jsdelivr.net/gh/" + GITHUB_REPO + "@main/version.json",
        "https://fastly.jsdelivr.net/gh/" + GITHUB_REPO + "@main/version.json",
        "https://raw.githubusercontent.com/" + GITHUB_REPO + "/main/version.json",
        "https://github.com/" + GITHUB_REPO + "/raw/main/version.json"
    };

    private JSONObject httpGetJson(String u, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setRequestMethod("GET");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "Mozilla/5.0 xuexitong-helper");
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            return new JSONObject(sb.toString());
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private JSONObject fetchVersionJsonFast() {
        final AtomicReference<JSONObject> winner = new AtomicReference<>();
        final CountDownLatch latch = new CountDownLatch(1);
        for (final String u : VERSION_URLS) {
            Thread t = new Thread(() -> {
                JSONObject o = httpGetJson(u, 4000);
                if (o != null && !o.optString("version", "").isEmpty()) {
                    if (winner.compareAndSet(null, o)) latch.countDown();
                }
            }, "xxt-ver");
            t.setDaemon(true);
            t.start();
        }
        try {
            latch.await(4500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) { }
        return winner.get();
    }

    private static class ReleaseInfo {
        String version = "";
        String notes = "";
        String apk = "";
        String cdn = "";
    }

    private static String stripV(String tag) {
        if (tag == null) return "";
        tag = tag.trim();
        return (tag.startsWith("v") || tag.startsWith("V")) ? tag.substring(1) : tag;
    }

    /** 读取仓库里的 version.json（jsDelivr 等 CDN，几秒内可回）。 */
    private ReleaseInfo fetchVersionJson(String baseUrl) throws Exception {
        HttpURLConnection c = null;
        try {
            String u = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(3500);
            c.setReadTimeout(3500);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) xuexitong-helper");
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            JSONObject o = new JSONObject(sb.toString());
            ReleaseInfo r = new ReleaseInfo();
            r.version = stripV(o.optString("version", ""));
            r.notes = o.optString("notes", "");
            r.apk = o.optString("apk", "");
            r.cdn = o.optString("apk_cdn", "");
            return r.version.isEmpty() ? null : r;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 备用：读 github.com/releases/latest 的 302 拿 tag，不经过限流的 API。 */
    private ReleaseInfo fetchViaRedirect() {
        String u = "https://github.com/" + GITHUB_REPO + "/releases/latest";
        for (int i = 0; i < 4; i++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(u).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) xuexitong-helper");
                int code = c.getResponseCode();
                String loc = c.getHeaderField("Location");
                if (code >= 300 && code < 400 && loc != null) {
                    if (loc.startsWith("/")) loc = "https://github.com" + loc;
                    u = loc;
                }
                int idx = u.indexOf("/tag/");
                if (idx >= 0) {
                    String tag = u.substring(idx + 5).split("[/?#]")[0];
                    if (!tag.isEmpty()) {
                        ReleaseInfo r = new ReleaseInfo();
                        r.version = stripV(tag);
                        r.apk = "https://github.com/" + GITHUB_REPO + "/releases/download/v" + r.version
                                + "/xuexitong-helper-v" + r.version + ".apk";
                        return r;
                    }
                }
                if (code < 300 || code >= 400) return null;
            } catch (Exception e) {
                return null;
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return null;
    }

    /** 备用：GitHub API（能拿到更新说明和实际资产名）。 */
    private ReleaseInfo fetchViaApi() {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(RELEASES_LATEST).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "xuexitong-helper");
            if (conn.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            JSONObject rel = new JSONObject(sb.toString());
            ReleaseInfo r = new ReleaseInfo();
            r.version = stripV(rel.optString("tag_name", ""));
            r.notes = rel.optString("body", "");
            JSONArray assets = rel.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    if (a.optString("name", "").toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        r.apk = a.optString("browser_download_url", "");
                        break;
                    }
                }
            }
            return r.version.isEmpty() ? null : r;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void checkForUpdate() {
        if (checking) return;
        checking = true;
        useBrowserFallback = false;
        pendingApkCdn = "";
        downloadBtn.setVisibility(View.GONE);
        updateStatus.setVisibility(View.VISIBLE);
        updateStatus.setTextColor(cSub);
        updateStatus.setText("正在检查更新…");
        pendingDownloadUrl = "";
        pendingPageUrl = "";

        new Thread(() -> {
            // 多路并发：jsDelivr 等 CDN + GitHub 跳转 + API，谁先返回先收，最多等 4.5 秒，取版本号最高的结果。
            ExecutorService pool = Executors.newFixedThreadPool(6);
            CompletionService<ReleaseInfo> cs = new ExecutorCompletionService<>(pool);
            int total = 0;
            for (final String u : VERSION_JSON_URLS) {
                cs.submit(() -> fetchVersionJson(u));
                total++;
            }
            cs.submit(this::fetchViaRedirect);
            total++;
            cs.submit(this::fetchViaApi);
            total++;
            ReleaseInfo best = null;
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(4500);
            for (int done = 0; done < total; done++) {
                long remain = deadline - System.nanoTime();
                if (remain <= 0) break;
                try {
                    Future<ReleaseInfo> f = cs.poll(remain, TimeUnit.NANOSECONDS);
                    if (f == null) break;
                    ReleaseInfo r = f.get();
                    if (r != null && !r.version.isEmpty()
                            && (best == null || compareVersions(r.version, best.version) > 0)) {
                        if (r.apk.isEmpty() && !r.cdn.isEmpty()) r.apk = r.cdn;
                        best = r;
                    }
                } catch (Exception ignored) { }
            }
            pool.shutdownNow();

            final ReleaseInfo rel = best;
            ui.post(() -> {
                checking = false;
                if (rel == null) {
                    updateStatus.setTextColor(cSub);
                    updateStatus.setText("检查失败（网络不可用或超时），点“检查更新”重试");
                    return;
                }
                String latest = rel.version;
                if (compareVersions(latest, versionName) <= 0) {
                    updateStatus.setTextColor(cSub);
                    updateStatus.setText("已是最新版本（v" + versionName + "）");
                    return;
                }
                String apkUrl = rel.apk;
                if (apkUrl.isEmpty()) {
                    apkUrl = "https://github.com/" + GITHUB_REPO + "/releases/download/v" + latest
                            + "/xuexitong-helper-v" + latest + ".apk";
                }
                pendingApkCdn = rel.cdn;
                pendingDownloadUrl = apkUrl;
                updateStatus.setTextColor(cAccent);
                updateStatus.setText("发现新版本 v" + latest + "（当前 v" + versionName + "）" + (rel.notes.isEmpty() ? "" : "\n" + rel.notes));
                downloadBtn.setText("下载并安装 v" + latest);
                downloadBtn.setVisibility(View.VISIBLE);
            });
        }, "xxt-update-check").start();
    }

    /** Compare dotted version strings; returns >0 when a is newer than b. */
    private static int compareVersions(String a, String b) {
        String[] pa = a.replaceAll("[^0-9.]", "").split("\\.");
        String[] pb = b.replaceAll("[^0-9.]", "").split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = 0, y = 0;
            try { x = i < pa.length && !pa[i].isEmpty() ? Integer.parseInt(pa[i]) : 0; } catch (Exception ignored) { }
            try { y = i < pb.length && !pb[i].isEmpty() ? Integer.parseInt(pb[i]) : 0; } catch (Exception ignored) { }
            if (x != y) return x > y ? 1 : -1;
        }
        return 0;
    }

    /** 旧入口保留兼容：调用新的直连下载。 */
    private void startDownload(String url) {
        startDownload();
    }

    /** 应用内直接下载（带进度），先走 CDN 镜像，失败再走 GitHub 原地址。 */
    private void startDownload() {
        if (downloading) return;
        downloading = true;
        useBrowserFallback = false;
        downloadBtn.setVisibility(View.GONE);
        updateStatus.setTextColor(cAccent);
        updateStatus.setText("正在下载 0%…");
        final String[] mirrors = new String[]{pendingApkCdn, pendingDownloadUrl};
        new Thread(() -> {
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_SUBDIR);
            File out = new File(dir, DOWNLOAD_NAME);
            Exception last = null;
            for (String u : mirrors) {
                if (u == null || u.trim().isEmpty()) continue;
                try {
                    if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("无法创建下载目录");
                    if (out.exists()) out.delete();
                    downloadTo(u, out);
                    downloading = false;
                    ui.post(this::installDownloadedApk);
                    return;
                } catch (Exception e) {
                    last = e;
                    if (out.exists()) out.delete();
                }
            }
            downloading = false;
            final String reason = last == null ? "网络错误" : (last.getMessage() == null ? "网络错误" : last.getMessage());
            ui.post(() -> {
                updateStatus.setTextColor(cSub);
                updateStatus.setText("下载失败（" + reason + "），可以点下面按钮改用浏览器下载");
                useBrowserFallback = true;
                downloadBtn.setText("用浏览器下载");
                downloadBtn.setVisibility(View.VISIBLE);
            });
        }, "xxt-update-download").start();
    }

    private void downloadTo(String url, File out) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(8000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) xuexitong-helper");
            int code = c.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            long total = c.getContentLengthLong();
            int lastShown = -1;
            try (InputStream in = c.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[16384];
                long done = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    fos.write(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        final int pct = (int) (done * 100 / total);
                        if (pct / 4 != lastShown) {
                            lastShown = pct / 4;
                            final long fd = done, ft = total;
                            ui.post(() -> {
                                if (downloading && updateStatus != null) {
                                    updateStatus.setText(String.format(Locale.US, "正在下载 %d%%（%.1f / %.1f MB）…", pct, fd / 1048576.0, ft / 1048576.0));
                                }
                            });
                        }
                    } else if (done / 131072 != lastShown) {
                        lastShown = (int) (done / 131072);
                        final long fd = done;
                        ui.post(() -> {
                            if (downloading && updateStatus != null) updateStatus.setText(String.format(Locale.US, "正在下载 %.1f MB…", fd / 1048576.0));
                        });
                    }
                }
                fos.flush();
            }
            if (out.length() < 100000) throw new IllegalStateException("文件不完整");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void installDownloadedApk() {
        try {
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_SUBDIR);
            File apk = new File(dir, DOWNLOAD_NAME);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(install);
            updateStatus.setTextColor(cSub);
            updateStatus.setText("下载完成。如果没有弹出安装界面，请在系统下载管理中打开该 APK。");
        } catch (Exception e) {
            toast("下载完成，但无法自动打开安装界面，请到“文件管理 → Android/data/" + getPackageName() + "/files/Download/updates”安装");
            updateStatus.setTextColor(cSub);
            updateStatus.setText("下载完成，请到文件管理中找到 updates/xxt-update.apk 手动安装。");
        }
    }

    // ---------------------------------------------------------------- helpers

    private int color(int res) {
        return ContextCompat.getColor(this, res);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}