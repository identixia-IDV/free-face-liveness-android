package com.identixia.openface;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.identixia.openface.liveness.FaceResult;
import com.identixia.openface.liveness.LivenessEngine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Start screen: opens the live camera, or checks a photo from the gallery. */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int MAX_FACES = 10;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::onPhotoPicked);

    private ImageView photoView;
    private FaceOverlayView overlay;
    private TextView resultView;
    /** Counts picked photos, so a slow result of an earlier photo is ignored. */
    private int photoNumber;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        photoView = findViewById(R.id.photo);
        overlay = findViewById(R.id.overlay);
        resultView = findViewById(R.id.result);

        findViewById(R.id.cameraButton).setOnClickListener(
                v -> startActivity(new Intent(this, CameraActivity.class)));
        findViewById(R.id.galleryButton).setOnClickListener(
                v -> photoPicker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }

    private void onPhotoPicked(@Nullable Uri uri) {
        if (uri == null) return;
        int number = ++photoNumber;
        photoView.setImageDrawable(null);
        overlay.clear();
        resultView.setText(R.string.analyzing);
        worker.execute(() -> checkPhoto(uri, number));
    }

    private void checkPhoto(Uri uri, int number) {
        Bitmap photo;
        try {
            photo = PhotoLoader.load(getContentResolver(), uri);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            Log.e(TAG, "Could not load the photo", e);
            showError(R.string.error_photo, number);
            return;
        }
        try {
            List<FaceResult> faces = LivenessEngine.get(this).analyze(photo, MAX_FACES);
            runOnUiThread(() -> showResult(photo, faces, number));
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not analyze the photo", e);
            showError(R.string.error_engine, number);
        }
    }

    private void showError(@StringRes int message, int number) {
        runOnUiThread(() -> {
            if (number == photoNumber) resultView.setText(message);
        });
    }

    private void showResult(Bitmap photo, List<FaceResult> faces, int number) {
        if (number != photoNumber) return;
        photoView.setImageBitmap(photo);
        if (faces.isEmpty()) {
            resultView.setText(R.string.no_face_in_photo);
            return;
        }

        List<FaceOverlayView.Item> items = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < faces.size(); i++) {
            FaceResult face = faces.get(i);
            String verdict = getString(face.isReal() ? R.string.real : R.string.fake);
            int score = percent(face.liveness);
            items.add(new FaceOverlayView.Item(face.left, face.top, face.right, face.bottom,
                    getColor(face.isReal() ? R.color.real : R.color.fake),
                    getString(R.string.verdict_with_score, verdict, score), null));

            if (i > 0) text.append("\n\n");
            text.append(getString(R.string.photo_result, i + 1, verdict, score, modelScores(face)));
            int reason = qualityReason(face.quality);
            if (reason != 0) text.append('\n').append(getString(R.string.photo_low_quality, getString(reason)));
        }
        overlay.show(items, photo.getWidth(), photo.getHeight(), false);
        resultView.setText(text);
    }

    private String modelScores(FaceResult face) {
        return getString(R.string.model_scores, percent(face.textureScore), percent(face.contextScore),
                percent(face.sceneScore));
    }

    private static int percent(float value) {
        return Math.round(value * 100);
    }

    @StringRes
    private static int qualityReason(FaceResult.Quality quality) {
        switch (quality) {
            case TOO_CLOSE:
                return R.string.reason_too_close;
            case TOO_SMALL:
                return R.string.reason_too_small;
            case TOO_DARK:
                return R.string.reason_too_dark;
            default:
                return 0;
        }
    }
}
