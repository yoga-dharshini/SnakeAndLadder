package com.arsnakeladder.app.ar;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.Config;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Point;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.Trackable;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableApkTooOldException;
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException;
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException;
import com.google.ar.core.exceptions.UnavailableSdkTooOldException;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;

import java.util.List;

/**
 * Manages the ARCore Session lifecycle, display geometry, automatic spatial anchor placement,
 * and tap-to-place hit-testing fallback.
 */
public class ARManager implements DisplayManager.DisplayListener {

    private static final String TAG = "ARManager";
    private static final int STABLE_FRAMES_REQUIRED = 12;
    private static final float AUTO_PLACE_DISTANCE_METERS = 0.90f;
    private static final float AUTO_PLACE_HEIGHT_OFFSET = -0.18f;

    public enum Status {
        SCANNING,
        ANCHORED,
        TAP_FALLBACK,
        TRACKING_LOST
    }

    public interface StatusListener {
        void onStatusChanged(Status status);
    }

    private final Context context;
    private final Display display;
    private Session session;
    private Anchor boardAnchor;
    private boolean installRequested = false;
    private boolean viewportChanged = false;
    private int viewportWidth = 1;
    private int viewportHeight = 1;

    private int stableTrackingFrames = 0;
    private int totalScanningFrames = 0;
    private boolean autoPlacementEnabled = true;
    private Status currentStatus = Status.SCANNING;
    private StatusListener statusListener;

    // Pending tap coordinates from UI thread (guarded by tapLock)
    private final Object tapLock = new Object();
    private boolean hasPendingTap = false;
    private float pendingTapX;
    private float pendingTapY;

    public ARManager(Activity activity) {
        this.context = activity.getApplicationContext();
        WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        this.display = wm != null ? wm.getDefaultDisplay() : null;
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
    }

    public String resumeSession(Activity activity) {
        try {
            if (session == null) {
                ArCoreApk.InstallStatus installStatus =
                        ArCoreApk.getInstance().requestInstall(activity, !installRequested);
                if (installStatus == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true;
                    return null;
                }

                session = new Session(activity);
                Config config = new Config(session);
                config.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);
                config.setFocusMode(Config.FocusMode.AUTO);
                config.setLightEstimationMode(Config.LightEstimationMode.AMBIENT_INTENSITY);
                session.configure(config);
            }

            session.resume();
            DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                dm.registerDisplayListener(this, null);
            }
            viewportChanged = true;
            return null;
        } catch (UnavailableArcoreNotInstalledException
                | UnavailableUserDeclinedInstallationException e) {
            return "Please install Google Play Services for AR (ARCore) to play.";
        } catch (UnavailableApkTooOldException e) {
            return "Please update Google Play Services for AR.";
        } catch (UnavailableSdkTooOldException e) {
            return "Please update this app to use ARCore.";
        } catch (UnavailableDeviceNotCompatibleException e) {
            return "This device does not support ARCore.";
        } catch (CameraNotAvailableException e) {
            return "Camera not available. Please restart the app.";
        } catch (Exception e) {
            Log.e(TAG, "Failed to create/resume AR session", e);
            return "AR session error: " + e.getMessage();
        }
    }

    public void pauseSession() {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            dm.unregisterDisplayListener(this);
        }
        if (session != null) {
            session.pause();
        }
    }

    public void destroySession() {
        detachAnchor();
        if (session != null) {
            session.close();
            session = null;
        }
    }

    public void onSurfaceChanged(int width, int height) {
        viewportWidth = Math.max(1, width);
        viewportHeight = Math.max(1, height);
        viewportChanged = true;
    }

    public Session getSession() {
        return session;
    }

    public Anchor getBoardAnchor() {
        return boardAnchor;
    }

    public boolean hasAnchoredBoard() {
        return boardAnchor != null && boardAnchor.getTrackingState() == TrackingState.TRACKING;
    }

    public void queueTap(float x, float y) {
        synchronized (tapLock) {
            pendingTapX = x;
            pendingTapY = y;
            hasPendingTap = true;
        }
    }

    public void resetAnchor() {
        detachAnchor();
        stableTrackingFrames = 0;
        totalScanningFrames = 0;
        autoPlacementEnabled = true;
        updateStatus(Status.SCANNING);
    }

    private void detachAnchor() {
        if (boardAnchor != null) {
            boardAnchor.detach();
            boardAnchor = null;
        }
    }

    /**
     * Updates the ARCore session for the current GL frame and handles automatic/tap anchor placement.
     */
    public Frame updateFrame(int cameraTextureId) throws CameraNotAvailableException {
        if (session == null) {
            return null;
        }

        if (viewportChanged && display != null) {
            session.setDisplayGeometry(display.getRotation(), viewportWidth, viewportHeight);
            viewportChanged = false;
        }

        session.setCameraTextureName(cameraTextureId);
        Frame frame = session.update();
        Camera camera = frame.getCamera();

        if (camera.getTrackingState() != TrackingState.TRACKING) {
            stableTrackingFrames = 0;
            updateStatus(Status.TRACKING_LOST);
            return frame;
        }

        // Handle user tap fallback / manual repositioning
        boolean tapReady = false;
        float tapX = 0f;
        float tapY = 0f;
        synchronized (tapLock) {
            if (hasPendingTap) {
                tapReady = true;
                tapX = pendingTapX;
                tapY = pendingTapY;
                hasPendingTap = false;
            }
        }

        if (tapReady && boardAnchor == null) {
            tryTapPlace(frame, camera, tapX, tapY);
        }

        // Automatic spatial anchor placement once tracking is stable
        if (boardAnchor == null && autoPlacementEnabled) {
            stableTrackingFrames++;
            totalScanningFrames++;
            if (stableTrackingFrames >= STABLE_FRAMES_REQUIRED) {
                createAutoAnchorInFrontOfCamera(camera);
            } else if (totalScanningFrames > 150) {
                updateStatus(Status.TAP_FALLBACK);
            } else {
                updateStatus(Status.SCANNING);
            }
        } else if (boardAnchor != null) {
            updateStatus(Status.ANCHORED);
        }

        return frame;
    }

    private void createAutoAnchorInFrontOfCamera(Camera camera) {
        try {
            Pose camPose = camera.getDisplayOrientedPose();
            // Camera forward is -Z in camera local space
            float[] zAxis = camPose.getZAxis();
            float fx = -zAxis[0];
            float fz = -zAxis[2];
            float horizLen = (float) Math.sqrt(fx * fx + fz * fz);
            if (horizLen < 0.001f) {
                fx = 0f;
                fz = -1f;
            } else {
                fx /= horizLen;
                fz /= horizLen;
            }

            float tx = camPose.tx() + fx * AUTO_PLACE_DISTANCE_METERS;
            float ty = camPose.ty() + AUTO_PLACE_HEIGHT_OFFSET;
            float tz = camPose.tz() + fz * AUTO_PLACE_DISTANCE_METERS;

            // Orient board level with gravity (+Y up) and facing the user
            float yawRad = (float) Math.atan2(fx, fz);
            float halfYaw = yawRad * 0.5f;
            float[] rotation = new float[]{
                    0f,
                    (float) Math.sin(halfYaw),
                    0f,
                    (float) Math.cos(halfYaw)
            };

            Pose targetPose = new Pose(new float[]{tx, ty, tz}, rotation);
            boardAnchor = session.createAnchor(targetPose);
            autoPlacementEnabled = false;
            updateStatus(Status.ANCHORED);
        } catch (Exception e) {
            Log.w(TAG, "Auto anchor failed, falling back to tap placement", e);
            autoPlacementEnabled = false;
            updateStatus(Status.TAP_FALLBACK);
        }
    }

    private void tryTapPlace(Frame frame, Camera camera, float x, float y) {
        List<HitResult> hits = frame.hitTest(x, y);
        for (HitResult hit : hits) {
            Trackable trackable = hit.getTrackable();
            boolean validPlane = (trackable instanceof Plane)
                    && ((Plane) trackable).isPoseInPolygon(hit.getHitPose());
            boolean validPoint = (trackable instanceof Point)
                    && ((Point) trackable).getOrientationMode()
                    == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL;

            if (validPlane || validPoint) {
                Pose hitPose = hit.getHitPose();
                Pose camPose = camera.getDisplayOrientedPose();
                float fx = hitPose.tx() - camPose.tx();
                float fz = hitPose.tz() - camPose.tz();
                float yawRad = (float) Math.atan2(fx, fz);
                float halfYaw = yawRad * 0.5f;
                Pose leveledPose = new Pose(
                        new float[]{hitPose.tx(), hitPose.ty(), hitPose.tz()},
                        new float[]{0f, (float) Math.sin(halfYaw), 0f, (float) Math.cos(halfYaw)});
                boardAnchor = session.createAnchor(leveledPose);
                autoPlacementEnabled = false;
                updateStatus(Status.ANCHORED);
                return;
            }
        }
    }

    private void updateStatus(Status newStatus) {
        if (newStatus != currentStatus) {
            currentStatus = newStatus;
            if (statusListener != null) {
                statusListener.onStatusChanged(newStatus);
            }
        }
    }

    @Override
    public void onDisplayAdded(int displayId) {}

    @Override
    public void onDisplayRemoved(int displayId) {}

    @Override
    public void onDisplayChanged(int displayId) {
        viewportChanged = true;
    }
}
