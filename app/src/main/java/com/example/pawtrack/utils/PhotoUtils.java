package com.example.pawtrack.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.util.Base64;
import android.util.Log;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Prepares pet photos locally so camera images are not uploaded at full size. */
public final class PhotoUtils {

    private static final String TAG = "PhotoUtils";
    private static final int MAX_IMAGE_DIMENSION = 1280;
    private static final int JPEG_QUALITY = 85;
    private static final long MAX_RAW_BYTES = 4L * 1024L * 1024L;
    /** Target size for photos stored as base64 data URIs in the Realtime Database. */
    private static final int DATA_URI_MAX_BYTES = 350 * 1024;

    private PhotoUtils() {
        // Utility class.
    }

    /** Creates a compressed local copy for demo mode or other local-only flows. */
    public static String createScaledJpeg(Context context, Uri uri, String fileName) {
        if (uri == null || context == null) {
            return "";
        }
        File folder = new File(context.getFilesDir(), "pet_photos");
        if (!folder.exists() && !folder.mkdirs()) {
            Log.w(TAG, "Could not create photo directory");
            return "";
        }
        String safeName = fileName == null || fileName.trim().isEmpty() ? "pet.jpg" : fileName.trim();
        if (!safeName.toLowerCase(Locale.ROOT).endsWith(".jpg")
                && !safeName.toLowerCase(Locale.ROOT).endsWith(".jpeg")) {
            safeName += ".jpg";
        }
        File destination = new File(folder, safeName);

        Bitmap bitmap = decodeSampledBitmap(context, uri, MAX_IMAGE_DIMENSION);
        if (bitmap == null) {
            return copyOriginal(context, uri, safeName);
        }
        Bitmap oriented = applyExifOrientation(context, uri, bitmap);
        try {
            try (FileOutputStream out = new FileOutputStream(destination)) {
                if (!oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    return copyOriginal(context, uri, safeName);
                }
            }
            return destination.getAbsolutePath();
        } catch (Exception e) {
            Log.w(TAG, "Could not save scaled pet photo", e);
            return copyOriginal(context, uri, safeName);
        } finally {
            recycleIfDifferent(bitmap, oriented);
        }
    }

    /** Copies a picked image into app-private storage without changing its bytes. */
    public static String copyToAppStorage(Context context, Uri uri, String fileName) {
        return createScaledJpeg(context, uri, fileName);
    }

    private static byte[] readScaledJpeg(Context context, Uri uri,
                                         int maxDimension, int quality) {
        if (uri == null || context == null) {
            return null;
        }
        Bitmap bitmap = decodeSampledBitmap(context, uri, maxDimension);
        Bitmap oriented = bitmap == null ? null : applyExifOrientation(context, uri, bitmap);
        if (oriented != null) {
            try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                if (oriented.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                    return output.toByteArray();
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not encode scaled pet photo", e);
            } finally {
                recycleIfDifferent(bitmap, oriented);
            }
        }
        Log.w(TAG, "Decode failed, falling back to raw bytes: " + uri);
        return readRawBytes(context, uri, DATA_URI_MAX_BYTES);
    }

    /** Alias with the default size/quality settings. */
    public static byte[] readScaledJpeg(Context context, Uri uri) {
        return readScaledJpeg(context, uri, MAX_IMAGE_DIMENSION, JPEG_QUALITY);
    }

    /**
     * Compresses the picked image and returns it as a data URI suitable for storing
     * directly inside the Realtime Database (works without Cloud Storage).
     */
    public static String readScaledDataUri(Context context, Uri uri) {
        if (uri == null || context == null) {
            return null;
        }
        int[][] attempts = {
                {1280, 85},
                {960, 70},
                {640, 60},
                {480, 50}
        };
        for (int[] attempt : attempts) {
            byte[] jpeg = readScaledJpeg(context, uri, attempt[0], attempt[1]);
            if (jpeg != null && jpeg.length <= DATA_URI_MAX_BYTES) {
                return toDataUri(jpeg);
            }
        }
        byte[] raw = readRawBytes(context, uri, DATA_URI_MAX_BYTES);
        if (raw != null) {
            return toDataUri(raw);
        }
        return null;
    }

    private static String toDataUri(byte[] bytes) {
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    /** Reads the original bytes, capped at {@code maxBytes}. */
    public static byte[] readRawBytes(Context context, Uri uri, long maxBytes) {
        if (uri == null || context == null) {
            return null;
        }
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            long total = 0L;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    Log.w(TAG, "Image too large to upload raw: " + uri);
                    return null;
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (Exception e) {
            Log.w(TAG, "Could not read pet photo", e);
            return null;
        }
    }

    private static String copyOriginal(Context context, Uri uri, String fileName) {
        File folder = new File(context.getFilesDir(), "pet_photos");
        if (!folder.exists() && !folder.mkdirs()) {
            Log.w(TAG, "Could not create photo directory");
            return "";
        }
        File destination = new File(folder, fileName);
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(destination)) {
            if (in == null) {
                return "";
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return destination.getAbsolutePath();
        } catch (Exception e) {
            Log.w(TAG, "Could not copy pet photo", e);
            return "";
        }
    }

    private static Bitmap decodeSampledBitmap(Context context, Uri uri, int maxDimension) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            BitmapFactory.decodeStream(in, null, bounds);
        } catch (Exception e) {
            Log.w(TAG, "Could not inspect pet photo", e);
            return null;
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        int sampleSize = 1;
        while ((bounds.outWidth / sampleSize) > maxDimension
                || (bounds.outHeight / sampleSize) > maxDimension) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            return BitmapFactory.decodeStream(in, null, options);
        } catch (Exception e) {
            Log.w(TAG, "Could not decode pet photo", e);
            return null;
        }
    }

    private static Bitmap applyExifOrientation(Context context, Uri uri, Bitmap bitmap) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return bitmap;
            }
            ExifInterface exif = new ExifInterface(in);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90f);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180f);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270f);
                    break;
                default:
                    return bitmap;
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        } catch (Exception e) {
            Log.w(TAG, "Could not apply photo orientation", e);
            return bitmap;
        }
    }

    private static void recycleIfDifferent(Bitmap first, Bitmap second) {
        if (second != first && second != null && !second.isRecycled()) {
            second.recycle();
        }
        if (first != null && !first.isRecycled()) {
            first.recycle();
        }
    }
}
