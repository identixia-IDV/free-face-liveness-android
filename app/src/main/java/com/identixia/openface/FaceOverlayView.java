package com.identixia.openface;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/** Draws labelled face boxes over an image or preview that is shown with "fitCenter" scaling. */
public class FaceOverlayView extends View {

    /** A face box in image pixels with its label. */
    public static final class Item {
        final float left;
        final float top;
        final float right;
        final float bottom;
        final int color;
        final String title;
        @Nullable
        final String detail;

        public Item(float left, float top, float right, float bottom, int color, String title,
                    @Nullable String detail) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.color = color;
            this.title = title;
            this.detail = detail;
        }
    }

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float padding;

    private List<Item> items = Collections.emptyList();
    private int imageWidth;
    private int imageHeight;
    private boolean mirrored;

    public FaceOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        padding = 6 * density;
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(3 * density);
        titlePaint.setTextSize(18 * density);
        titlePaint.setFakeBoldText(true);
        titlePaint.setColor(context.getColor(R.color.label_text));
        detailPaint.setTextSize(12 * density);
        detailPaint.setColor(context.getColor(R.color.label_text));
    }

    /** Set {@code mirrored} when the picture below is shown mirrored but the boxes are not. */
    public void show(List<Item> items, int imageWidth, int imageHeight, boolean mirrored) {
        this.items = items;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.mirrored = mirrored;
        invalidate();
    }

    public void clear() {
        show(Collections.emptyList(), 0, 0, false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (imageWidth <= 0 || imageHeight <= 0) return;
        float scale = Math.min(getWidth() / (float) imageWidth, getHeight() / (float) imageHeight);
        float offsetX = (getWidth() - imageWidth * scale) / 2;
        float offsetY = (getHeight() - imageHeight * scale) / 2;
        for (Item item : items) {
            float left = mirrored ? imageWidth - item.right : item.left;
            float right = mirrored ? imageWidth - item.left : item.right;
            rect.set(offsetX + left * scale, offsetY + item.top * scale,
                    offsetX + right * scale, offsetY + item.bottom * scale);
            boxPaint.setColor(item.color);
            canvas.drawRect(rect, boxPaint);
            drawLabel(canvas, item);
        }
    }

    /** Draws the label above the box, moved as needed to stay inside the view. */
    private void drawLabel(Canvas canvas, Item item) {
        float titleHeight = titlePaint.getTextSize();
        float detailHeight = item.detail == null ? 0 : detailPaint.getTextSize() + padding;
        float width = titlePaint.measureText(item.title);
        if (item.detail != null) width = Math.max(width, detailPaint.measureText(item.detail));
        width += 2 * padding;
        float height = titleHeight + detailHeight + 2 * padding;

        float x = Math.max(0, Math.min(rect.left, getWidth() - width));
        float y = Math.max(0, rect.top - height);
        labelPaint.setColor(item.color);
        canvas.drawRect(x, y, x + width, y + height, labelPaint);
        float baseline = y + padding + titleHeight * 0.85f;
        canvas.drawText(item.title, x + padding, baseline, titlePaint);
        if (item.detail != null) canvas.drawText(item.detail, x + padding, baseline + detailHeight, detailPaint);
    }
}
