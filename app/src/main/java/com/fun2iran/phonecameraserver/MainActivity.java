package com.fun2iran.phonecameraserver;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Build;
import android.view.Gravity;
import android.widget.*;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

public class MainActivity extends Activity {
    private TextView status, files;
    private LinearLayout list;
    private static final int REQ_CAMERA = 41;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        refreshFiles();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 32, 28, 24);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = new TextView(this);
        title.setText("Phone Camera Recorder");
        title.setTextSize(23);
        root.addView(title);
        status = new TextView(this);
        status.setText("ضبط قطعه‌ای MP4؛ برای شروع مجوز دوربین لازم است.");
        status.setTextSize(16);
        status.setPadding(0, 24, 0, 18);
        root.addView(status);
        Button start = new Button(this);
        start.setText("شروع ضبط");
        root.addView(start);
        start.setOnClickListener(v -> startRecording());
        Button stop = new Button(this);
        stop.setText("توقف ضبط");
        root.addView(stop);
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, RecorderService.class);
            i.setAction(RecorderService.ACTION_STOP);
            startService(i);
            status.setText("درخواست توقف ارسال شد.");
        });
        Button refresh = new Button(this);
        refresh.setText("به‌روزرسانی فهرست ویدئوها");
        root.addView(refresh);
        refresh.setOnClickListener(v -> refreshFiles());
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void startRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        Intent i = new Intent(this, RecorderService.class);
        i.setAction(RecorderService.ACTION_START);
        ContextCompat.startForegroundService(this, i);
        status.setText("درخواست شروع ضبط ارسال شد. اعلان دائمی وضعیت ضبط را نشان می‌دهد.");
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == REQ_CAMERA && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startRecording();
    }

    private void refreshFiles() {
        if (list == null) return;
        list.removeAllViews();
        File dir = new File(getExternalFilesDir(null), "recordings");
        File[] videos = dir.listFiles((d, n) -> n.endsWith(".mp4"));
        if (videos == null || videos.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("هنوز ویدئویی ثبت نشده است.");
            list.addView(empty);
            return;
        }
        Arrays.sort(videos, Comparator.comparingLong(File::lastModified).reversed());
        for (File f : videos) {
            Button item = new Button(this);
            item.setText(f.getName() + "  |  " + (f.length() / 1024) + " KB");
            item.setOnClickListener(v -> {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(androidx.core.content.FileProvider.getUriForFile(this, "com.fun2iran.phonecameraserver.files", f), "video/mp4");
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try { startActivity(view); }
                catch (Exception e) { Toast.makeText(this, "پخش‌کننده‌ای پیدا نشد.", Toast.LENGTH_SHORT).show(); }
            });
            list.addView(item);
        }
    }

    @Override protected void onResume() { super.onResume(); refreshFiles(); }
}
