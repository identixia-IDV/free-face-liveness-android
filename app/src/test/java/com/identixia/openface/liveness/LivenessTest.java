package com.identixia.openface.liveness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.identixia.openface.liveness.LivenessTracker.TrackedFace;
import com.identixia.openface.liveness.LivenessTracker.Verdict;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class LivenessTest {

    private static FaceResult face(float x, float score) {
        return new FaceResult(x, 200, x + 200, 440, 120, score, score, score, 720, 960);
    }

    private static Verdict run(LivenessTracker tracker, float x, float score, int from, int to) {
        Verdict verdict = null;
        for (int t = from; t <= to; t += 100) {
            verdict = tracker.update(Collections.singletonList(face(x, score)), t).get(0).verdict;
        }
        return verdict;
    }

    @Test
    public void weightsAddUpAndAgreementIsKept() {
        assertEquals(1f, LivenessFusion.WEIGHT_TEXTURE + LivenessFusion.WEIGHT_CONTEXT
                + LivenessFusion.WEIGHT_SCENE, 1e-6f);
        assertEquals(0.9f, LivenessFusion.fuse(0.9f, 0.9f, 0.9f), 1e-5f);
        assertEquals(0.5f, LivenessFusion.mergeViews(0.9f, 0.1f), 1e-5f);
    }

    @Test
    public void screenCaughtByContextModelsIsFake() {
        // Texture alone says live, as measured on a simulated phone screen.
        assertTrue(LivenessFusion.fuse(0.91f, 0.01f, 0.01f) < 0.1f);
    }

    @Test
    public void oneConfidentFakeBlocksLukewarmLiveVotes() {
        assertTrue(LivenessFusion.fuse(0.9f, 0.9f, 0.02f) < LivenessFusion.REAL_THRESHOLD);
    }

    @Test
    public void extremeScoresStayFinite() {
        assertTrue(LivenessFusion.fuse(0f, 1f, 1f) > 0 && LivenessFusion.fuse(1f, 1f, 1f) < 1);
    }

    @Test
    public void qualityFlagsUnusableFaces() {
        assertEquals(FaceResult.Quality.GOOD, face(200, 0.9f).quality);
        assertEquals(FaceResult.Quality.TOO_CLOSE,
                new FaceResult(20, 50, 700, 800, 120, 1, 1, 1, 720, 960).quality);
        assertEquals(FaceResult.Quality.TOO_CLOSE,
                new FaceResult(-80, 200, 120, 440, 120, 1, 1, 1, 720, 960).quality);
        assertEquals(FaceResult.Quality.TOO_SMALL,
                new FaceResult(200, 200, 260, 270, 120, 1, 1, 1, 720, 960).quality);
        assertEquals(FaceResult.Quality.TOO_DARK,
                new FaceResult(200, 200, 400, 440, 20, 1, 1, 1, 720, 960).quality);
    }

    @Test
    public void verdictNeedsTimeAndFrames() {
        LivenessTracker tracker = new LivenessTracker();
        assertEquals(Verdict.CHECKING, run(tracker, 200, 0.95f, 0, 500));
        assertEquals(Verdict.REAL, run(tracker, 200, 0.95f, 600, 600));
        // Slow phone: enough time but too few frames.
        tracker.reset();
        for (int t = 0; t <= 900; t += 300) {
            assertEquals(Verdict.CHECKING, tracker.update(Collections.singletonList(face(200, 0.95f)), t).get(0).verdict);
        }
        assertEquals(Verdict.REAL, run(tracker, 200, 0.95f, 1200, 1200));
    }

    @Test
    public void singleBadFrameDoesNotFlipButSteadyFakeDoes() {
        LivenessTracker tracker = new LivenessTracker();
        run(tracker, 200, 0.97f, 0, 1500);
        assertEquals(Verdict.REAL, run(tracker, 200, 0.3f, 1600, 1600));
        assertEquals(Verdict.FAKE, run(tracker, 200, 0.05f, 1700, 2300));
    }

    @Test
    public void replacedOrReturningFaceStartsOver() {
        LivenessTracker tracker = new LivenessTracker();
        assertEquals(Verdict.REAL, run(tracker, 100, 0.97f, 0, 1000));
        assertEquals(Verdict.CHECKING, run(tracker, 450, 0.97f, 1100, 1100));
        tracker.reset();
        assertEquals(Verdict.REAL, run(tracker, 100, 0.97f, 0, 1000));
        assertEquals(Verdict.CHECKING, run(tracker, 100, 0.97f, 1700, 1700));
    }

    @Test
    public void unusableFramesDropTheVerdict() {
        LivenessTracker tracker = new LivenessTracker();
        run(tracker, 200, 0.97f, 0, 1000);
        Verdict verdict = Verdict.REAL;
        for (int t = 1100; t <= 1800; t += 100) {
            FaceResult dark = new FaceResult(200, 200, 400, 440, 10, 1, 1, 1, 720, 960);
            verdict = tracker.update(Collections.singletonList(dark), t).get(0).verdict;
        }
        assertEquals(Verdict.CHECKING, verdict);
    }

    @Test
    public void twoFacesKeepSeparateVerdicts() {
        LivenessTracker tracker = new LivenessTracker();
        List<TrackedFace> last = null;
        for (int t = 0; t <= 1000; t += 100) {
            boolean swap = t % 200 == 0;
            FaceResult real = face(50, 0.97f);
            FaceResult fake = face(450, 0.05f);
            last = tracker.update(swap ? Arrays.asList(fake, real) : Arrays.asList(real, fake), t);
        }
        for (TrackedFace f : last) {
            assertEquals(f.face.left < 200 ? Verdict.REAL : Verdict.FAKE, f.verdict);
        }
        assertFalse(last.isEmpty());
    }
}
