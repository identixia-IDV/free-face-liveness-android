package com.identixia.openface;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraInfoUnavailableException;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.identixia.openface.liveness.FaceResult;
import com.identixia.openface.liveness.LivenessEngine;
import com.identixia.openface.liveness.LivenessTracker;
import com.identixia.openface.liveness.LivenessTracker.TrackedFace;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs the liveness check on the front or back camera stream. */
public class CameraActivity extends AppCompatActivity {

    private static final String TAG = "CameraActivity";
    private static final String STATE_FRONT = "front";
    private static final int MAX_FACES = 3;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String> permissionRequest =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    this::onPermissionResult);

    private PreviewView previewView;
    private FaceOverlayView overlay;
    private TextView hintView;
    private Button switchButton;

    @Nullable
    private ProcessCameraProvider cameras;
    private boolean useFront = true;
    /** The analyzer of the current camera. Late results of an earlier one are ignored. */
    @Nullable
    private FrameAnalyzer analyzer;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera);
        previewView = findViewById(R.id.preview);
        overlay = findViewById(R.id.overlay);
        hintView = findViewById(R.id.hint);
        switchButton = findViewById(R.id.switchButton);
        if (savedInstanceState != null) useFront = savedInstanceState.getBoolean(STATE_FRONT, true);

        switchButton.setOnClickListener(v -> {
            useFront = !useFront;
            startCamera();
        });

        if (hasPermission()) {
            loadCameras();
        } else if (savedInstanceState == null) {
            permissionRequest.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Access may have been granted in the system settings.
        if (cameras == null && hasPermission()) loadCameras();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_FRONT, useFront);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        analyzer = null;
        worker.shutdown();
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void onPermissionResult(boolean granted) {
        if (granted) {
            loadCameras();
        } else {
            hintView.setText(R.string.error_permission);
        }
    }

    private void loadCameras() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (isDestroyed() || cameras != null) return;
            try {
                cameras = future.get();
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Could not load the cameras", e);
                hintView.setText(R.string.error_camera);
                return;
            }
            boolean front = hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA);
            boolean back = hasCamera(CameraSelector.DEFAULT_BACK_CAMERA);
            if (!front && !back) {
                hintView.setText(R.string.error_no_camera);
                return;
            }
            if (!(useFront ? front : back)) useFront = front;
            switchButton.setEnabled(front && back);
            startCamera();
        }, ContextCompat.getMainExecutor(this));
    }

    private boolean hasCamera(CameraSelector selector) {
        try {
            return cameras != null && cameras.hasCamera(selector);
        } catch (CameraInfoUnavailableException e) {
            return false;
        }
    }

    private void startCamera() {
        if (cameras == null) return;
        overlay.clear();
        hintView.setText(R.string.hint_no_face);

        // Preview and analysis both use 4:3, so they show the same field of view.
        Preview preview = new Preview.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build())
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(new Size(1280, 960),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setOutputImageRotationEnabled(true)
                .build();
        // The front preview is shown mirrored, but its analysis frames are not.
        analyzer = new FrameAnalyzer(useFront);
        analysis.setAnalyzer(worker, analyzer);

        cameras.unbindAll();
        try {
            cameras.bindToLifecycle(this,
                    useFront ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA,
                    preview, analysis);
        } catch (IllegalArgumentException | IllegalStateException e) {
            Log.e(TAG, "Could not start the camera", e);
            hintView.setText(R.string.error_camera);
        }
    }

    private final class FrameAnalyzer implements ImageAnalysis.Analyzer {
        private final LivenessTracker tracker = new LivenessTracker();
        private final boolean mirrored;

        FrameAnalyzer(boolean mirrored) {
            this.mirrored = mirrored;
        }

        @Override
        public void analyze(@NonNull ImageProxy image) {
            int width = image.getWidth();
            int height = image.getHeight();
            long timeMs = SystemClock.elapsedRealtime();
            try {
                ImageProxy.PlaneProxy plane = image.getPlanes()[0];
                List<FaceResult> faces = LivenessEngine.get(CameraActivity.this)
                        .analyze(plane.getBuffer(), width, height, plane.getRowStride(), MAX_FACES);
                List<TrackedFace> tracked = tracker.update(faces, timeMs);
                runOnUiThread(() -> {
                    if (analyzer == this) showFaces(tracked, width, height, mirrored);
                });
            } catch (RuntimeException e) {
                Log.e(TAG, "Could not analyze a frame", e);
                runOnUiThread(() -> {
                    if (analyzer != this) return;
                    overlay.clear();
                    hintView.setText(R.string.error_engine);
                });
            } finally {
                image.close();
            }
        }
    }

    private void showFaces(List<TrackedFace> faces, int width, int height, boolean mirrored) {
        List<FaceOverlayView.Item> items = new ArrayList<>();
        for (TrackedFace tracked : faces) {
            FaceResult face = tracked.face;
            int color;
            String title;
            switch (tracked.verdict) {
                case REAL:
                    color = R.color.real;
                    title = getString(R.string.verdict_with_score, getString(R.string.real), percent(tracked.score));
                    break;
                case FAKE:
                    color = R.color.fake;
                    title = getString(R.string.verdict_with_score, getString(R.string.fake), percent(tracked.score));
                    break;
                default:
                    color = R.color.checking;
                    title = getString(R.string.checking);
            }
            String detail = getString(R.string.model_scores, percent(face.textureScore),
                    percent(face.contextScore), percent(face.sceneScore));
            items.add(new FaceOverlayView.Item(face.left, face.top, face.right, face.bottom,
                    getColor(color), title, detail));
        }
        overlay.show(items, width, height, mirrored);

        String hint = faces.isEmpty() ? getString(R.string.hint_no_face) : qualityHint(faces.get(0).face.quality);
        // Setting the same text again would make screen readers repeat it on every frame.
        if (!hint.contentEquals(hintView.getText())) hintView.setText(hint);
    }

    private String qualityHint(FaceResult.Quality quality) {
        @StringRes int hint;
        switch (quality) {
            case TOO_CLOSE:
                hint = R.string.hint_too_close;
                break;
            case TOO_SMALL:
                hint = R.string.hint_too_small;
                break;
            case TOO_DARK:
                hint = R.string.hint_too_dark;
                break;
            default:
                return "";
        }
        return getString(hint);
    }

    private static int percent(float value) {
        return Math.round(value * 100);
    }
}
