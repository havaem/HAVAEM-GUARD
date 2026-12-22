package com.havaem.guard;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * A miniature of Home in one theme: the status card with its mark and button, then a card
 * with two switches. Drawn from the theme's own colours, so what it shows is what the page
 * will look like.
 */
final class ThemePreviewView extends View {
    /** Height / width. */
    static final float ASPECT = 1.36f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final String appName;
    private final String headline;
    private final RectF rect = new RectF();
    private final RectF page = new RectF();
    private final Path clip = new Path();
    private final Path check = new Path();
    private final float dp;
    private final android.graphics.drawable.Drawable bell;

    private int bg, surface, border, text, text2, accent, fill, tonalButton, tonalButtonText;
    private int heroStart, heroCenter, heroEnd, markTint, mark, trackOff, thumb;
    private LinearGradient heroShader;
    private float heroShaderLeft = Float.NaN;
    private boolean checked;

    ThemePreviewView(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        bell = context.getDrawable(R.drawable.ic_stat_bell).mutate();
        appName = context.getString(R.string.app_name);
        headline = context.getString(R.string.status_protected);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setTheme(Resources.Theme theme) {
        bg = AppColors.get(theme, R.attr.pal_bg);
        surface = AppColors.get(theme, R.attr.pal_surface);
        border = AppColors.get(theme, R.attr.pal_floating_border);
        text = AppColors.get(theme, R.attr.pal_text_primary);
        text2 = AppColors.get(theme, R.attr.pal_text_secondary);
        accent = AppColors.get(theme, R.attr.pal_blue);
        fill = AppColors.get(theme, R.attr.pal_primary_fill);
        tonalButton = over(AppColors.get(theme, R.attr.pal_button_tonal), surface);
        tonalButtonText = AppColors.get(theme, R.attr.pal_button_tonal_text);
        heroStart = AppColors.get(theme, R.attr.pal_hero_start);
        heroCenter = AppColors.get(theme, R.attr.pal_hero_center);
        heroEnd = AppColors.get(theme, R.attr.pal_hero_end);
        markTint = AppColors.get(theme, R.attr.pal_status_value_green_bg);
        mark = AppColors.get(theme, R.attr.pal_badge_text_green);
        trackOff = AppColors.get(theme, R.attr.pal_switch_track_off);
        thumb = AppColors.get(theme, R.attr.pal_switch_thumb);
        heroShader = null;
        invalidate();
    }

    void setChecked(boolean checked) {
        if (this.checked == checked) return;
        this.checked = checked;
        invalidate();
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, resolveSize(Math.round(width * ASPECT), heightMeasureSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        // Selection ring around the page, in the theme's own accent.
        float ring = 2.5f * dp;
        float inset = ring + 3f * dp;
        if (checked) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(ring);
            paint.setColor(accent);
            rect.set(ring / 2f, ring / 2f, w - ring / 2f, h - ring / 2f);
            canvas.drawRoundRect(rect, 17f * dp, 17f * dp, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        page.set(inset, inset, w - inset, h - inset);
        float pw = page.width();
        float ph = page.height();
        float pageRadius = 13f * dp;
        clip.reset();
        clip.addRoundRect(page, pageRadius, pageRadius, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        canvas.drawColor(bg);

        float side = pw * 0.06f;
        textPaint.setTextAlign(Paint.Align.LEFT);
        drawText(canvas, appName, page.left + side, page.top + ph * 0.095f, pw * 0.6f, ph * 0.056f,
                Fonts.title(), text);

        // Status card: the bell mark on its disc, the headline and the button.
        rect.set(page.left + side, page.top + ph * 0.135f, page.right - side, page.top + ph * 0.66f);
        if (heroShader == null || heroShaderLeft != rect.left) {
            heroShader = new LinearGradient(rect.left, 0f, rect.right, 0f,
                    new int[] {heroStart, heroCenter, heroEnd}, null, Shader.TileMode.CLAMP);
            heroShaderLeft = rect.left;
        }
        paint.setShader(heroShader);
        canvas.drawRoundRect(rect, 9f * dp, 9f * dp, paint);
        paint.setShader(null);
        float cx = rect.centerX();
        float heroTop = rect.top;
        float heroWidth = rect.width();
        float r = ph * 0.085f;
        float discY = heroTop + ph * 0.13f;
        paint.setColor(markTint);
        canvas.drawCircle(cx, discY, r, paint);
        bell.setBounds(Math.round(cx - r * 0.55f), Math.round(discY - r * 0.55f),
                Math.round(cx + r * 0.55f), Math.round(discY + r * 0.55f));
        bell.setTint(mark);
        bell.draw(canvas);
        textPaint.setTextAlign(Paint.Align.CENTER);
        drawText(canvas, headline, cx, heroTop + ph * 0.295f, heroWidth * 0.8f, ph * 0.058f,
                Fonts.title(), text);
        bar(canvas, cx - heroWidth * 0.32f, heroTop + ph * 0.33f, heroWidth * 0.64f, ph * 0.018f, withAlpha(text2, 0.6f));
        bar(canvas, cx - heroWidth * 0.42f, heroTop + ph * 0.4f, heroWidth * 0.84f, ph * 0.085f, tonalButton);
        bar(canvas, cx - heroWidth * 0.15f, heroTop + ph * 0.433f, heroWidth * 0.3f, ph * 0.02f, tonalButtonText);

        // Switches; bar() reuses rect, so the card's bounds are kept in locals.
        float left = page.left + side;
        float right = page.right - side;
        float top = page.top + ph * 0.69f;
        rect.set(left, top, right, page.bottom + 12f * dp);
        paint.setColor(surface);
        canvas.drawRoundRect(rect, 9f * dp, 9f * dp, paint);
        float switchW = pw * 0.17f;
        float switchH = ph * 0.05f;
        for (int i = 0; i < 2; i++) {
            float y = top + ph * (0.045f + 0.13f * i);
            float switchLeft = right - side - switchW;
            bar(canvas, left + side, y + ph * 0.004f, pw * (0.42f - 0.08f * i), ph * 0.026f, withAlpha(text, 0.85f));
            bar(canvas, left + side, y + ph * 0.05f, pw * 0.5f, ph * 0.016f, withAlpha(text2, 0.5f));
            bar(canvas, switchLeft, y, switchW, switchH, i == 0 ? fill : trackOff);
            paint.setColor(thumb);
            canvas.drawCircle(i == 0 ? switchLeft + switchW - switchH / 2f : switchLeft + switchH / 2f,
                    y + switchH / 2f, switchH * 0.38f, paint);
        }

        canvas.restoreToCount(save);
        stroke(canvas, page, pageRadius, border);

        if (checked) {
            // Check badge in the top-right corner of the page.
            float badge = 8.5f * dp;
            float badgeX = page.right - badge * 0.55f;
            float badgeY = page.top + badge * 0.55f;
            paint.setColor(accent);
            canvas.drawCircle(badgeX, badgeY, badge + 1.5f * dp, paint);
            paint.setColor(contrastOn(accent));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * dp);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            check.reset();
            check.moveTo(badgeX - badge * 0.45f, badgeY + badge * 0.02f);
            check.lineTo(badgeX - badge * 0.1f, badgeY + badge * 0.36f);
            check.lineTo(badgeX + badge * 0.48f, badgeY - badge * 0.3f);
            canvas.drawPath(check, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** Single line of text with its baseline at {@code baseline}, shrunk to fit {@code maxWidth}. */
    private void drawText(Canvas canvas, String value, float left, float baseline, float maxWidth,
            float size, android.graphics.Typeface typeface, int color) {
        textPaint.setTypeface(typeface);
        textPaint.setColor(color);
        textPaint.setTextSize(size);
        float width = textPaint.measureText(value);
        if (width > maxWidth) textPaint.setTextSize(size * maxWidth / width);
        canvas.drawText(value, left, baseline, textPaint);
    }

    private void bar(Canvas canvas, float left, float top, float width, float height, int color) {
        paint.setColor(color);
        rect.set(left, top, left + width, top + height);
        canvas.drawRoundRect(rect, height / 2f, height / 2f, paint);
    }

    private void stroke(Canvas canvas, RectF bounds, float radius, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, dp * 0.75f));
        paint.setColor(color);
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static int over(int tint, int base) {
        float a = Color.alpha(tint) / 255f;
        return Color.rgb(
                Math.round(Color.red(tint) * a + Color.red(base) * (1f - a)),
                Math.round(Color.green(tint) * a + Color.green(base) * (1f - a)),
                Math.round(Color.blue(tint) * a + Color.blue(base) * (1f - a)));
    }

    private static int withAlpha(int color, float alpha) {
        return Color.argb(Math.round(Color.alpha(color) * alpha),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    /** White or near-black, whichever reads better on {@code color}. */
    private static int contrastOn(int color) {
        double l = 0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color);
        return l > 160 ? 0xFF111111 : Color.WHITE;
    }
}
