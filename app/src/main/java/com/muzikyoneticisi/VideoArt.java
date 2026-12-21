package com.muzikyoneticisi;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.net.URLEncoder;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Albüm resmi yerine sessiz, döngülü YouTube videosu: arama, an seçme, tam ekran. */
public final class VideoArt {
    private VideoArt() {}

    private static final Pattern ID = Pattern.compile("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})");
    private static final Pattern T = Pattern.compile("[?&#](?:t|start)=(\\d+)");

    public static String idFrom(String url) {
        if (url == null) return null;
        Matcher m = ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    public static int startFrom(String url) {
        if (url == null) return 0;
        Matcher m = T.matcher(url);
        try { return m.find() ? Integer.parseInt(m.group(1)) : 0; } catch (Exception e) { return 0; }
    }

    /** Kayıt biçimi: "id|başlangıç sn". */
    public static String[] parse(String saved) {
        if (saved == null || !saved.contains("|")) return null;
        return saved.split("\\|");
    }

    /** Sayfadaki video öğesini ekranı kaplatır, sessize alır, başlangıca döngüler ve süreyi bildirir. */
    static String script(int start) {
        return "(function(){if(window.__va){window.__vs=" + start + ";return}window.__va=1;window.__vs=" + start + ";"
                + "var st=document.createElement('style');st.textContent='html,body{overflow:hidden!important;background:#000!important}"
                + "video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;"
                + "object-fit:cover!important;z-index:2147483647!important;background:#000!important}';document.head.appendChild(st);"
                + "setInterval(function(){var v=document.querySelector('video');if(!v)return;v.muted=true;v.volume=0;"
                + "if(v.paused)v.play().catch(function(){});"
                + "if(!v.__b){v.__b=1;v.addEventListener('ended',function(){v.currentTime=window.__vs;v.play()})}"
                + "try{if(window.A)A.rep(v.currentTime,v.duration||0)}catch(e){}},400);"
                + "window.seek=function(t){var v=document.querySelector('video');if(v){v.currentTime=t;v.play()}};})()";
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    public static WebView create(Context c, Object bridge) {
        WebView w = new WebView(c);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        w.setBackgroundColor(Color.BLACK);
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient());
        Bridge br = bridge instanceof Bridge ? (Bridge) bridge : new Bridge();
        br.web = w;
        w.setTag(br);
        w.addJavascriptInterface(br, "A");
        return w;
    }

    /** Gömülü oynatıcı sayfası: sessiz, kontrolsüz, döngülü; ekranı kırparak kaplar (object-fit: cover gibi). */
    static String embedHtml(String id, int start) {
        return "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>"
                + "html,body{margin:0;height:100%;overflow:hidden;background:#000}"
                + "#p{position:fixed;left:50%;top:50%;width:max(100vw,177.78vh);height:max(56.25vw,100vh);transform:translate(-50%,-50%);border:0;pointer-events:none}"
                + "</style></head><body><div id='p'></div><script src='https://www.youtube.com/iframe_api'></script><script>"
                + "var S=" + start + ",pl;"
                + "function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'" + id + "',"
                + "playerVars:{autoplay:1,mute:1,controls:0,playsinline:1,rel:0,start:S,modestbranding:1,disablekb:1,fs:0,iv_load_policy:3,origin:'https://www.youtube.com'},"
                + "events:{onReady:function(e){e.target.mute();e.target.seekTo(S,true);e.target.playVideo()},"
                + "onStateChange:function(e){if(e.data===0){pl.seekTo(S,true);pl.playVideo()}else if(e.data===5||e.data===-1){pl.playVideo()}},"
                + "onError:function(e){A.err(e.data)}}})}"
                + "setInterval(function(){try{A.rep(pl.getCurrentTime(),pl.getDuration())}catch(x){}},400);"
                + "setTimeout(function(){try{if(!pl||pl.getPlayerState()===-1&&pl.getCurrentTime()==0)A.err(-1)}catch(x){A.err(-2)}},9000);"
                + "window.seek=function(t){try{pl.seekTo(t,true);pl.playVideo()}catch(x){}};"
                + "</script></body></html>";
    }

    /** Önce gömülü oynatıcıyla dener (YouTube sayfası görünmez); gömme kapalıysa izleme sayfasına düşüp videoyu ekrana yayar. */
    public static void load(WebView w, String id, int start) {
        Object t = w.getTag();
        if (t instanceof Bridge) { Bridge b = (Bridge) t; b.id = id; b.start = start; b.fellBack = false; }
        w.setWebViewClient(new WebViewClient());
        w.loadDataWithBaseURL("https://www.youtube.com", embedHtml(id, start), "text/html", "utf-8", null);
    }

    static void loadWatch(WebView w, String id, int start) {
        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(script(start), null);
            }
        });
        w.loadUrl("https://m.youtube.com/watch?v=" + id + "&t=" + start + "s");
    }

    public static void stop(WebView w) {
        w.loadUrl("about:blank");
    }

    // ------------------------------------------------------------ tam ekran

    public static void fullscreen(Activity a, String id, int start) {
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(Color.BLACK);
        WebView w = create(a, null);
        root.addView(w, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout x = new FrameLayout(a);
        x.setBackground(Theme.rounded(0x99000000, 22));
        x.addView(new IconView(a, IconView.CLOSE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        x.setOnClickListener(v -> d.dismiss());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(Theme.dp(44), Theme.dp(44), Gravity.TOP | Gravity.END);
        xp.topMargin = Theme.dp(36); xp.rightMargin = Theme.dp(14);
        root.addView(x, xp);
        d.setContentView(root);
        d.setOnDismissListener(di -> { stop(w); w.destroy(); });
        d.show();
        load(w, id, start);
    }

    // ------------------------------------------------------------ arama + an seçme

    public static final class Bridge {
        volatile double cur, dur;
        WebView web;
        String id;
        int start;
        boolean fellBack;
        @JavascriptInterface public void rep(double c, double d) { cur = c; dur = d; }
        @JavascriptInterface public void err(int code) {
            if (fellBack || web == null || id == null) return;
            fellBack = true;
            web.post(() -> { try { loadWatch(web, id, start); } catch (Exception ignored) { } });
        }
    }

    public static void pick(Activity a, String query, BiConsumer<String, Integer> done) {
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Theme.BG));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Theme.BG);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(8), Theme.dp(34), Theme.dp(8), Theme.dp(6));
        FrameLayout close = new FrameLayout(a);
        close.setBackground(Theme.rippleCircle(0));
        close.addView(new IconView(a, IconView.CLOSE, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        close.setOnClickListener(v -> d.dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        TextView title = Theme.text(a, "YouTube’da video seç", 16, Theme.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout body = new FrameLayout(a);
        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(col);

        final WebView[] search = {create(a, null)};
        body.addView(search[0], new FrameLayout.LayoutParams(-1, -1));
        final boolean[] picked = {false};
        search[0].setWebViewClient(new WebViewClient() {
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                String id = idFrom(url);
                if (id == null || picked[0] || !url.contains("youtube.com")) return;
                picked[0] = true;
                v.post(() -> {
                    body.removeView(v);
                    v.loadUrl("about:blank");
                    v.destroy();
                    title.setText("Videonun en güzel yerini seç");
                    step2(a, d, body, id, startFrom(url), done);
                });
            }
        });
        String q;
        try { q = URLEncoder.encode(query, "UTF-8"); } catch (Exception e) { q = ""; }
        search[0].loadUrl("https://m.youtube.com/results?search_query=" + q);
        d.setOnKeyListener((di, code, ev) -> {
            if (code == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                if (!picked[0] && search[0].canGoBack()) { search[0].goBack(); return true; }
                d.dismiss();
                return true;
            }
            return false;
        });
        d.setOnDismissListener(di -> { if (!picked[0]) { try { search[0].destroy(); } catch (Exception ignore) {} } });
        d.show();
    }

    private static void step2(Activity a, Dialog d, FrameLayout body, String id, int start, BiConsumer<String, Integer> done) {
        Bridge br = new Bridge();
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        WebView w = create(a, br);
        int h = (int) (a.getResources().getDisplayMetrics().widthPixels * 9f / 16f);
        box.addView(w, new LinearLayout.LayoutParams(-1, h));

        TextView time = Theme.text(a, Utils.dur(start * 1000L), 22, Theme.TEXT, true);
        time.setGravity(Gravity.CENTER);
        box.addView(time, pad(18));
        TextView hint = Theme.text(a, "Çubuğu kaydır: video o ana atlar. Albüm resminde buradan başlayıp döngüde oynar.", 12, Theme.TEXT2, false);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint, pad(6));
        SeekBar sb = new SeekBar(a);
        sb.setMax(1000);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        sp.topMargin = Theme.dp(10); sp.leftMargin = Theme.dp(12); sp.rightMargin = Theme.dp(12);
        box.addView(sb, sp);

        final int[] chosen = {start};
        final boolean[] userDrag = {false};
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (u && br.dur > 0) { chosen[0] = (int) (br.dur * p / 1000); time.setText(Utils.dur(chosen[0] * 1000L)); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { userDrag[0] = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                userDrag[0] = false;
                if (br.dur > 0) w.evaluateJavascript("seek(" + chosen[0] + ")", null);
            }
        });

        TextView ok = Theme.text(a, "Bu anı albüm resmi yap", 15, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Theme.rippleRound(Theme.ACCENT, 18));
        ok.setOnClickListener(v -> {
            int s = userDrag[0] || chosen[0] != 0 ? chosen[0] : (int) br.cur;
            d.dismiss();
            done.accept(id, s);
        });
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-1, Theme.dp(50));
        op.topMargin = Theme.dp(18); op.leftMargin = Theme.dp(18); op.rightMargin = Theme.dp(18);
        box.addView(ok, op);
        TextView now = Theme.text(a, "Şu an oynayan yerden al", 13, Theme.TEXT2, true);
        now.setGravity(Gravity.CENTER);
        now.setPadding(0, Theme.dp(14), 0, Theme.dp(14));
        now.setOnClickListener(v -> { d.dismiss(); done.accept(id, (int) br.cur); });
        box.addView(now, new LinearLayout.LayoutParams(-1, -2));

        body.addView(box, new FrameLayout.LayoutParams(-1, -1));
        load(w, id, start);

        Handler hd = new Handler(Looper.getMainLooper());
        Runnable[] tk = new Runnable[1];
        tk[0] = () -> {
            if (!d.isShowing()) return;
            if (!userDrag[0] && br.dur > 0) {
                sb.setProgress((int) (1000 * br.cur / br.dur));
                time.setText(Utils.dur((long) br.cur * 1000L));
                chosen[0] = (int) br.cur;
            }
            hd.postDelayed(tk[0], 400);
        };
        hd.postDelayed(tk[0], 600);
        d.setOnDismissListener(di -> { hd.removeCallbacksAndMessages(null); try { w.destroy(); } catch (Exception ignore) {} });
    }

    private static LinearLayout.LayoutParams pad(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(top);
        return lp;
    }
}
