package com.identixia.openface;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorSpace;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.InputStream;

/** Loads a gallery photo upright, in sRGB, and at a size close to the camera frames. */
final class PhotoLoader {

    /** Same as the long side of the camera frames, so both inputs are scored alike. */
    private static final int MAX_SIDE = 1280;

    private PhotoLoader() {
    }

    static Bitmap load(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        decode(resolver, uri, options);
        int longSide = Math.max(options.outWidth, options.outHeight);
        if (longSide <= 0) throw new IOException("Not a readable image");

        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            options.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB);
        }
        options.inSampleSize = 1;
        while (longSide / (options.inSampleSize * 2) >= MAX_SIDE) options.inSampleSize *= 2;
        Bitmap bitmap = decode(resolver, uri, options);
        if (bitmap == null) throw new IOException("Not a readable image");

        Matrix matrix = new Matrix();
        float scale = Math.min(1f, MAX_SIDE / (float) Math.max(bitmap.getWidth(), bitmap.getHeight()));
        matrix.postScale(scale, scale);
        applyExif(resolver, uri, matrix);
        if (!matrix.isIdentity()) {
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        }
        if (bitmap.getConfig() != Bitmap.Config.ARGB_8888) {
            bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false);
        }
        return bitmap;
    }

    private static Bitmap decode(ContentResolver resolver, Uri uri, BitmapFactory.Options options)
            throws IOException {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open " + uri);
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    private static void applyExif(ContentResolver resolver, Uri uri, Matrix matrix) throws IOException {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return;
            ExifInterface exif = new ExifInterface(in);
            if (exif.isFlipped()) matrix.postScale(-1, 1);
            matrix.postRotate(exif.getRotationDegrees());
        }
    }
}
