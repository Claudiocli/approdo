package it.approdo.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

/** WebView con un puntatore comandato dalle frecce del telecomando. */
@SuppressLint("ViewConstructor")
final class BrowserView extends FrameLayout {
    final WebView web;
    private final View pointer;
    private final String mobileAgent;
    private float x = -1, y = -1;
    private boolean pressed;
    private long downTime;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenDone;

    @SuppressLint("SetJavaScriptEnabled")
    BrowserView(Context c) {
        super(c);
        web = new WebView(c);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        // le pagine web non devono leggere i file dell'app
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        mobileAgent = s.getUserAgentString();
        web.setFocusable(false);
        addView(web, new LayoutParams(-1, -1));
        pointer = new Pointer(c);
        addView(pointer, new LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28)));
        setFocusable(true);
    }

    void setDesktop(boolean desktop) {
        web.getSettings().setUserAgentString(desktop
                ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
                : mobileAgent);
    }

    void showFullscreen(View v, WebChromeClient.CustomViewCallback done) {
        hideFullscreen();
        fullscreen = v;
        fullscreenDone = done;
        addView(v, new LayoutParams(-1, -1));
        pointer.bringToFront();
    }

    boolean hideFullscreen() {
        if (fullscreen == null) return false;
        removeView(fullscreen);
        fullscreen = null;
        fullscreenDone.onCustomViewHidden();
        return true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (x < 0) {
            x = w / 2f;
            y = h / 2f;
        }
        place();
    }

    private void place() {
        x = Math.max(0, Math.min(x, getWidth() - 1));
        y = Math.max(0, Math.min(y, getHeight() - 1));
        pointer.setTranslationX(x);
        pointer.setTranslationY(y);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        // più tieni premuto, più il puntatore accelera
        float step = Ui.dp(getContext(), Math.min(10 + e.getRepeatCount() * 3, 48));
        float edge = Ui.dp(getContext(), 24);
        int page = (int) (getHeight() * 0.7f);
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP:
                // in cima alla pagina e del riquadro, "su" torna alla barra degli indirizzi
                if (y <= edge && web.getScrollY() == 0 && fullscreen == null) return super.dispatchKeyEvent(e);
                if (down) {
                    y -= step;
                    if (y < edge) web.scrollBy(0, -Math.min((int) step * 2, web.getScrollY()));
                    place();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    y += step;
                    if (y > getHeight() - edge) web.scrollBy(0, (int) step * 2);
                    place();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) {
                    x -= step;
                    if (x < edge) web.scrollBy(-Math.min((int) step, web.getScrollX()), 0);
                    place();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) {
                    x += step;
                    if (x > getWidth() - edge) web.scrollBy((int) step, 0);
                    place();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (down && e.getRepeatCount() == 0) {
                    pressed = true;
                    downTime = SystemClock.uptimeMillis();
                    touch(MotionEvent.ACTION_DOWN);
                } else if (!down && pressed) {
                    pressed = false;
                    touch(MotionEvent.ACTION_UP);
                    postDelayed(this::showKeyboardForField, 250);
                }
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (down) web.scrollBy(0, -Math.min(page, web.getScrollY()));
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (down) web.scrollBy(0, page);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    private void touch(int action) {
        MotionEvent m = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        if (fullscreen != null) fullscreen.dispatchTouchEvent(m);
        else web.dispatchTouchEvent(m);
        m.recycle();
    }

    /** Se il clic è finito su un campo di testo, apre la tastiera. */
    private void showKeyboardForField() {
        web.evaluateJavascript("(function(){var e=document.activeElement;return !!e&&(e.isContentEditable"
                + "||e.tagName==='TEXTAREA'||(e.tagName==='INPUT'&&!/^(button|submit|checkbox|radio)$/i.test(e.type)))})()",
                r -> {
                    if (!"true".equals(r)) return;
                    web.setFocusable(true);
                    web.setFocusableInTouchMode(true);
                    web.requestFocus();
                    InputMethodManager i = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    i.showSoftInput(web, InputMethodManager.SHOW_IMPLICIT);
                });
    }

    /** Dopo aver scritto in un campo, il telecomando torna a guidare il puntatore. */
    void takeControl() {
        web.setFocusable(false);
        requestFocus();
    }

    private static final class Pointer extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();

        Pointer(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas canvas) {
            float u = getWidth() / 20f;
            arrow.rewind();
            arrow.moveTo(u, u);
            arrow.lineTo(u, 16 * u);
            arrow.lineTo(5.5f * u, 12 * u);
            arrow.lineTo(9 * u, 19 * u);
            arrow.lineTo(12.5f * u, 17.5f * u);
            arrow.lineTo(9.5f * u, 11 * u);
            arrow.lineTo(15 * u, 11 * u);
            arrow.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.ACCENT);
            canvas.drawPath(arrow, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f * u);
            paint.setColor(Color.WHITE);
            canvas.drawPath(arrow, paint);
        }
    }
}
