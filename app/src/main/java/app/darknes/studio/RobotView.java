package app.darknes.studio;

import android.content.Context;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

/** Animasyonlu robot. Onerilen boyut 92dp x 92dp. Surukleyince yer degistirir. */
public class RobotView extends FrameLayout {
    private final WebView web;
    private final View touch;
    private boolean ready = false;
    private String pending = "";
    private Runnable onSettingsClosed;
    private Mover mover;

    /** Robot ayri bir pencerede yuzerken pencereyi tasiyan taraf. */
    public interface Mover {
        int x();
        int y();
        void move(int x, int y);
        void dropped();
    }

    public void awake(boolean on) {
        if (on) web.onResume();
        else web.onPause();
    }

    public void setMover(Mover m) {
        mover = m;
    }

    public RobotView(Context context) {
        super(context);
        web = new WebView(context);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                ready = true;
                web.evaluateJavascript("skBot.mini();" + pending, null);
                pending = "";
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url.startsWith("skbot://") && onSettingsClosed != null) onSettingsClosed.run();
                return true;
            }
        });
        web.loadUrl("file:///android_asset/robot.html");
        addView(web, new LayoutParams(-1, -1));

        touch = new View(context);
        addView(touch, new LayoutParams(-1, -1));
        final int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        touch.setOnTouchListener(new OnTouchListener() {
            private float downX, downY, startX, startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = mover != null ? mover.x() : getX();
                        startY = mover != null ? mover.y() : getY();
                        moved = false;
                        if (mover == null) getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (Math.hypot(dx, dy) > slop) moved = true;
                        if (moved) {
                            if (mover != null) mover.move((int) (startX + dx), (int) (startY + dy));
                            else {
                                setX(startX + dx);
                                setY(startY + dy);
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            run("document.getElementById('gbot').click()");
                            RobotView.this.performClick();
                        } else if (mover != null) mover.dropped();
                        return true;
                }
                return false;
            }
        });
    }

    private void run(String code) {
        if (ready) web.evaluateJavascript(code, null);
        else pending += code + ";";
    }

    /** Donen renkli isik ve kayan yazi. */
    public void say(String text) {
        run("skBot.say(" + JSONObject.quote(text) + ")");
    }

    /** O an yapilan isi gozlerinde yazar ("Islem yazilari" ayarina uyar). */
    public void task(String text) {
        run("skBot.update('active'," + JSONObject.quote(text) + ")");
    }

    /** Bos durusa doner. */
    public void stop() {
        run("skBot.stop()");
    }

    /** Renk: 0-359 */
    public void setHue(int degrees) {
        run("skBot.hue(" + degrees + ")");
    }

    /** happy, heart, wink, side, wow, sleepy, roll, angry, sad, star, dizzy, laugh, scan */
    public void express(String name) {
        run("skBot.express(" + JSONObject.quote(name) + ")");
    }

    /** Ayar penceresi. Cagirmadan once gorunumu tam ekran yap, kapaninca kucult. */
    public void openSettings(final Runnable closed) {
        onSettingsClosed = new Runnable() {
            private Runnable after;
            { after = closed; }
            @Override
            public void run() {
                touch.setVisibility(VISIBLE);
                if (after != null) after.run();
            }
        };
        touch.setVisibility(GONE);
        run("skBot.edit()");
    }
}
