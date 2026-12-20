package com.kima.independent;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.media.Image;
import android.os.Build;
import android.os.SystemClock;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;

public final class HeadScrollService extends AccessibilityService implements LifecycleOwner {
    private static final String CHANNEL = "head_tracking";
    private static final String STOP = "com.kima.independent.STOP";
    private static final int NOTIFICATION_ID = 1;
    private static final int CALIBRATION_FRAMES = 8;
    private static final float TILT_DEGREES = 12f;
    static HeadScrollService connected;
    static Runnable stateChanged;

    private final LifecycleRegistry lifecycle = new LifecycleRegistry(this);
    private Executor mainExecutor;
    private FaceDetector detector;
    private ProcessCameraProvider camera;
    private ImageAnalysis analysis;
    private TrackingShortcut overlay;
    private boolean sessionActive;
    private boolean tracking;
    private boolean gestureInProgress;
    private int generation;
    private int interval;
    private float distance;
    private float neutralSum;
    private int neutralFrames;
    private long lastGesture;

    @Override
    public Lifecycle getLifecycle() {
        return lifecycle;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        mainExecutor = ContextCompat.getMainExecutor(this);
        lifecycle.setCurrentState(Lifecycle.State.STARTED);
        detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .build());
        connected = this;
        notifyStateChanged();
    }

    boolean hasSession() {
        return sessionActive;
    }

    boolean isCalibrating() {
        return tracking && neutralFrames < CALIBRATION_FRAMES;
    }

    boolean isTracking() {
        return tracking;
    }

    boolean startTracking(int intervalMs, float screenDistance) {
        interval = intervalMs;
        distance = screenDistance;
        try {
            if (!sessionActive) {
                Notification notification = trackingNotification();
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
                } else {
                    startForeground(NOTIFICATION_ID, notification);
                }
                sessionActive = true;
                showShortcut();
            }
            openCamera();
            return true;
        } catch (RuntimeException failure) {
            stopTracking();
            return false;
        }
    }

    private Notification trackingNotification() {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel(CHANNEL, "Head tracking", NotificationManager.IMPORTANCE_LOW));
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, HomeActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, HeadScrollService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return builder.setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Use the floating shortcut to pause head tracking.")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Stop tracking", stop).build())
                .setOngoing(true)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopTracking();
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private void showShortcut() {
        WindowManager windows = getSystemService(WindowManager.class);
        overlay = new TrackingShortcut(this, windows);
        overlay.setOnClickListener(view -> {
            if (tracking) {
                pauseCamera();
                notifyStateChanged();
            } else {
                openCamera();
            }
        });
        overlay.show();
    }

    private void openCamera() {
        if (tracking) {
            return;
        }
        tracking = true;
        overlay.setTracking(true);
        neutralSum = 0;
        neutralFrames = 0;
        notifyStateChanged();
        lastGesture = 0;
        int request = ++generation;
        var provider = ProcessCameraProvider.getInstance(this);
        provider.addListener(() -> {
            if (!tracking || request != generation) {
                return;
            }
            try {
                camera = provider.get();
                analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(mainExecutor, frame -> analyzeFrame(frame, request));
                camera.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                cameraFailed();
            } catch (ExecutionException | RuntimeException unavailable) {
                cameraFailed();
            }
        }, mainExecutor);
    }

    @ExperimentalGetImage
    private void analyzeFrame(ImageProxy frame, int request) {
        Image image = frame.getImage();
        if (image == null || request != generation || !tracking) {
            frame.close();
            return;
        }
        InputImage input = InputImage.fromMediaImage(image, frame.getImageInfo().getRotationDegrees());
        detector.process(input).addOnCompleteListener(mainExecutor, result -> {
            try {
                if (tracking && request == generation && result.isSuccessful()) {
                    updateTilt(result.getResult());
                }
            } finally {
                frame.close();
            }
        });
    }

    private void updateTilt(List<Face> faces) {
        if (faces.size() != 1) {
            return;
        }
        float pitch = faces.get(0).getHeadEulerAngleX();
        if (neutralFrames < CALIBRATION_FRAMES) {
            neutralSum += pitch;
            neutralFrames++;
            if (neutralFrames == CALIBRATION_FRAMES) {
                notifyStateChanged();
            }
            return;
        }

        float tilt = pitch - neutralSum / CALIBRATION_FRAMES;
        long now = SystemClock.uptimeMillis();
        if (Math.abs(tilt) < TILT_DEGREES || gestureInProgress || now - lastGesture < interval) {
            return;
        }
        if (dispatchScroll(tilt > 0)) {
            lastGesture = now;
        }
    }

    private boolean dispatchScroll(boolean towardTop) {
        WindowManager windows = getSystemService(WindowManager.class);
        Point size = new Point();
        if (Build.VERSION.SDK_INT >= 30) {
            Rect bounds = windows.getCurrentWindowMetrics().getBounds();
            size.set(bounds.width(), bounds.height());
        } else {
            windows.getDefaultDisplay().getRealSize(size);
        }

        float movement = size.y * distance * (towardTop ? 1 : -1);
        Path swipe = new Path();
        float x = size.x * .5f;
        float center = size.y * .5f;
        swipe.moveTo(x, center - movement / 2);
        swipe.lineTo(x, center + movement / 2);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(swipe, 0, 190))
                .build();
        gestureInProgress = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription completed) {
                gestureInProgress = false;
            }

            @Override
            public void onCancelled(GestureDescription cancelled) {
                gestureInProgress = false;
            }
        }, null);
        return gestureInProgress;
    }

    private void cameraFailed() {
        stopTracking();
        Toast.makeText(this, "KIMA could not open the front camera.", Toast.LENGTH_LONG).show();
    }

    private void pauseCamera() {
        tracking = false;
        generation++;
        if (analysis != null) {
            analysis.clearAnalyzer();
            if (camera != null) {
                camera.unbind(analysis);
            }
            analysis = null;
        }
        if (overlay != null) {
            overlay.setTracking(false);
        }
    }

    void stopTracking() {
        pauseCamera();
        if (overlay != null) {
            if (overlay.isAttachedToWindow()) {
                getSystemService(WindowManager.class).removeView(overlay);
            }
            overlay = null;
        }
        if (sessionActive) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            sessionActive = false;
        }
        notifyStateChanged();
    }

    private void notifyStateChanged() {
        if (stateChanged != null) {
            stateChanged.run();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        stopTracking();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        disconnect();
        lifecycle.setCurrentState(Lifecycle.State.DESTROYED);
        super.onDestroy();
    }

    private void disconnect() {
        if (connected == this) {
            connected = null;
        }
        stopTracking();
        if (detector != null) {
            detector.close();
            detector = null;
        }
    }
}
