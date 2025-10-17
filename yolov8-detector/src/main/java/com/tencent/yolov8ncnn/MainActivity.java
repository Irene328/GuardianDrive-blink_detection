package com.tencent.yolov8ncnn;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.Spinner;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import android.widget.SeekBar;
import android.widget.TextView;

public class MainActivity extends Activity implements SurfaceHolder.Callback
{
    public static final int REQUEST_CAMERA = 100;

    private Yolov8Ncnn yolov8ncnn = new Yolov8Ncnn();
    private int facing = 0;

    private Spinner spinnerModel;
    private Spinner spinnerCPUGPU;
    private int current_model = 0;
    private int current_cpugpu = 0;

    private SeekBar probSeekbar;
    private SeekBar iouSeekbar;
    private TextView probTextView;
    private TextView iouTextView;

    private SurfaceView cameraView;
    private TextView warningTextView;

    private Handler fatigueCheckHandler;
    private Runnable fatigueCheckRunnable;

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        cameraView = (SurfaceView) findViewById(R.id.cameraview);
        warningTextView = (TextView) findViewById(R.id.warning_textview);

        cameraView.getHolder().setFormat(PixelFormat.RGBA_8888);
        cameraView.getHolder().addCallback(this);

        Button buttonSwitchCamera = (Button) findViewById(R.id.buttonSwitchCamera);
        buttonSwitchCamera.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View arg0) {

                int new_facing = 1 - facing;

                yolov8ncnn.closeCamera();

                yolov8ncnn.openCamera(new_facing);

                facing = new_facing;
            }
        });

        spinnerModel = (Spinner) findViewById(R.id.spinnerModel);
        spinnerModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> arg0, View arg1, int position, long id)
            {
                if (position != current_model)
                {
                    current_model = position;
                    reload();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> arg0)
            {
            }
        });

        spinnerCPUGPU = (Spinner) findViewById(R.id.spinnerCPUGPU);
        spinnerCPUGPU.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> arg0, View arg1, int position, long id)
            {
                if (position != current_cpugpu)
                {
                    current_cpugpu = position;
                    reload();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> arg0)
            {
            }
        });

        probTextView = (TextView) findViewById(R.id.prob_textview);
        probSeekbar = (SeekBar) findViewById(R.id.prob_seekbar);
        probSeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float prob = progress / 100.f;
                probTextView.setText(String.format("%.2f", prob));
                yolov8ncnn.setThresholds(prob, iouSeekbar.getProgress() / 100.f);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        iouTextView = (TextView) findViewById(R.id.iou_textview);
        iouSeekbar = (SeekBar) findViewById(R.id.iou_seekbar);
        iouSeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float iou = progress / 100.f;
                iouTextView.setText(String.format("%.2f", iou));
                yolov8ncnn.setThresholds(probSeekbar.getProgress() / 100.f, iou);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        reload();

        fatigueCheckHandler = new Handler(Looper.getMainLooper());
        fatigueCheckRunnable = new Runnable() {
            @Override
            public void run() {
                int status = yolov8ncnn.getFatigueStatus();

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        switch (status) {
                            case 1: // FATIGUE_WARNING
                                warningTextView.setText("FATIGUE WARNING");
                                warningTextView.setVisibility(View.VISIBLE);
                                break;
                            case 2: // YAWN_WARNING
                                warningTextView.setText("YAWN WARNING");
                                warningTextView.setVisibility(View.VISIBLE);
                                break;
                            default: // NORMAL
                                warningTextView.setVisibility(View.GONE);
                                break;
                        }
                    }
                });

                fatigueCheckHandler.postDelayed(this, 250); // Check every 250ms
            }
        };
    }

    private void reload()
    {
        boolean ret_init = yolov8ncnn.loadModel(getAssets(), current_model, current_cpugpu);
        if (!ret_init)
        {
            Log.e("MainActivity", "yolov8ncnn loadModel failed");
        }
        yolov8ncnn.setThresholds(probSeekbar.getProgress() / 100.f, iouSeekbar.getProgress() / 100.f);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height)
    {
        yolov8ncnn.setOutputWindow(holder.getSurface());
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder)
    {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder)
    {
    }

    @Override
    public void onResume()
    {
        super.onResume();

        if (ContextCompat.checkSelfPermission(getApplicationContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_DENIED)
        {
            ActivityCompat.requestPermissions(this, new String[] {Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }

        yolov8ncnn.openCamera(facing);

        fatigueCheckHandler.post(fatigueCheckRunnable);
    }

    @Override
    public void onPause()
    {
        super.onPause();

        yolov8ncnn.closeCamera();

        fatigueCheckHandler.removeCallbacks(fatigueCheckRunnable);
    }
}
