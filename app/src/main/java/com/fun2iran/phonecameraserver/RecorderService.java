package com.fun2iran.phonecameraserver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.content.Context;
import android.util.Log;

import androidx.camera.core.CameraSelector;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.core.app.NotificationCompat;
import androidx.lifecycle.LifecycleService;
import androidx.camera.core.Preview;

import com.google.common.util.concurrent.ListenableFuture;
import java.io.File;
import java.util.concurrent.Executor;

public class RecorderService extends LifecycleService {
    public static final String ACTION_START = "com.fun2iran.phonecameraserver.START";
    public static final String ACTION_STOP = "com.fun2iran.phonecameraserver.STOP";
    private static final String CHANNEL = "recorder";
    private static final int NOTIFICATION_ID = 7;
    private static final long SEGMENT_MS = 60_000L;
    private static final long MAX_BYTES = 500L * 1024L * 1024L;
    private static final long MAX_AGE_MS = 24L * 60L * 60L * 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private ProcessCameraProvider cameraProvider;
    private PowerManager.WakeLock wakeLock;
    private boolean stopping = false;
    private boolean starting = false;
    private final Runnable rotate = () -> rotateSegment();

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        super.onStartCommand(intent, flags, startId);
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopRecorder();
            return START_NOT_STICKY;
        }
        createChannel();
        startForeground(NOTIFICATION_ID, notification("در حال آماده‌سازی دوربین"));
        if (!starting && recording == null) startCamera();
        return START_NOT_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "Camera recording", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }

    private Notification notification(String text) {
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setContentTitle("Phone Camera Recorder")
                .setContentText(text).setOngoing(true).build();
    }

    private void startCamera() {
        starting = true;
        try {
            PowerManager pm = (PowerManager)getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PhoneCameraServer:Recording");
            wakeLock.acquire(12 * 60 * 60 * 1000L);
        } catch (Exception e) { Log.w("RecorderService", "Wake lock unavailable", e); }

        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.SD))
                        .build();
                videoCapture = VideoCapture.withOutput(recorder);
                Preview preview = new Preview.Builder().build();
                // A preview surface is intentionally not required for background recording.
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, videoCapture);
                starting = false;
                startSegment();
            } catch (Exception e) {
                starting = false;
                Log.e("RecorderService", "Camera initialization failed", e);
                stopRecorder();
            }
        }, getMainExecutor());
    }

    private File recordingDir() {
        File dir = new File(getExternalFilesDir(null), "recordings");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private void startSegment() {
        if (stopping || videoCapture == null) return;
        pruneArchive();
        String name = "continuous_" + System.currentTimeMillis() + ".mp4";
        File file = new File(recordingDir(), name);
        FileOutputOptions output = new FileOutputOptions.Builder(file).build();
        PendingRecording pending = videoCapture.getOutput().prepareRecording(this, output);
        recording = pending.start(getMainExecutor(), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                updateNotification("ضبط فعال؛ قطعه‌های یک دقیقه‌ای");
            } else if (event instanceof VideoRecordEvent.Finalize) {
                recording = null;
                if (((VideoRecordEvent.Finalize) event).hasError()) {
                    Log.e("RecorderService", "Video finalize error: " + ((VideoRecordEvent.Finalize) event).getError());
                }
                if (!stopping) handler.postDelayed(this::startSegment, 250);
            }
        });
        handler.removeCallbacks(rotate);
        handler.postDelayed(rotate, SEGMENT_MS);
    }

    private void rotateSegment() {
        if (recording != null && !stopping) {
            Recording old = recording;
            recording = null;
            old.stop();
        }
    }

    private void pruneArchive() {
        File[] files = recordingDir().listFiles((d, n) -> n.startsWith("continuous_") && n.endsWith(".mp4"));
        if (files == null) return;
        java.util.Arrays.sort(files, java.util.Comparator.comparingLong(File::lastModified));
        long total = 0;
        for (File f : files) total += f.length();
        long now = System.currentTimeMillis();
        for (File f : files) {
            boolean tooOld = now - f.lastModified() > MAX_AGE_MS;
            boolean tooLarge = total > MAX_BYTES;
            if ((tooOld || tooLarge) && !f.equals(files[files.length - 1])) {
                long size = f.length();
                if (f.delete()) total -= size;
            }
        }
    }

    private void updateNotification(String message) {
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID, notification(message));
    }

    private void stopRecorder() {
        stopping = true;
        handler.removeCallbacks(rotate);
        if (recording != null) {
            Recording old = recording;
            recording = null;
            old.stop();
        }
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        stopping = true;
        handler.removeCallbacksAndMessages(null);
        if (recording != null) { try { recording.stop(); } catch (Exception ignored) {} recording = null; }
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
