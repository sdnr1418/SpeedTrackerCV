package com.example.speedtrackercv;

import android.Manifest;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.PointF;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.opencv.android.CameraBridgeViewBase;
import org.opencv.android.OpenCVLoader;
import org.opencv.core.Mat;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements CameraBridgeViewBase.CvCameraViewListener2, View.OnTouchListener {

    private static final String TAG = "SpeedTrackerCV";
    private static final int CAMERA_PERMISSION_REQUEST_CODE = 200;

    private CameraBridgeViewBase mOpenCvCameraView;
    private TextView mSpeedDisplayTextView;
    private Button mBtnReset;
    private Button mBtnConfirm;

    private List<PointF> mCalibrationPoints = new ArrayList<>();
    private int mFrameWidth = 0;
    private int mFrameHeight = 0;
    
    private int mSelectedPointIndex = -1;
    private static final float TOUCH_THRESHOLD = 60.0f; // Increased for better selection

    static {
        if (OpenCVLoader.initDebug()) {
            Log.d(TAG, "OpenCV SDK Initialization Successful.");
        } else {
            Log.e(TAG, "OpenCV SDK Initialization Failed.");
        }
        System.loadLibrary("speedtrackercv");
    }

    public native double processFrameNative(long matAddrRgba);
    public native void setCalibrationNative(float[] points, float realWidth, float realHeight);
    public native void setPreviewPointsNative(float[] points);
    public native void resetCalibrationNative();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        mSpeedDisplayTextView = findViewById(R.id.speed_text_display);
        mOpenCvCameraView = findViewById(R.id.camera_viewfinder);
        mBtnReset = findViewById(R.id.btn_reset_calib);
        mBtnConfirm = findViewById(R.id.btn_confirm_calib);

        mOpenCvCameraView.setVisibility(SurfaceView.VISIBLE);
        mOpenCvCameraView.setCameraIndex(0);
        mOpenCvCameraView.setCvCameraViewListener(this);
        mOpenCvCameraView.setOnTouchListener(this);

        mBtnReset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mCalibrationPoints.clear();
                resetCalibrationNative();
                updateNativePreview();
                Toast.makeText(MainActivity.this, "Points cleared.", Toast.LENGTH_SHORT).show();
            }
        });

        mBtnConfirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mCalibrationPoints.size() == 4) {
                    showPerspectiveInputDialog();
                }
            }
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            mOpenCvCameraView.setCameraPermissionGranted();
            mOpenCvCameraView.enableView();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST_CODE);
        }

        Toast.makeText(this, "Tap to add 4 points. Drag to move.", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                mOpenCvCameraView.setCameraPermissionGranted();
                mOpenCvCameraView.enableView();
            } else {
                Toast.makeText(this, "Camera Access is required.", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    @Override
    public void onCameraViewStarted(int width, int height) {
        mFrameWidth = width;
        mFrameHeight = height;
    }

    @Override
    public void onCameraViewStopped() {}

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        
        float viewWidth = mOpenCvCameraView.getWidth();
        float viewHeight = mOpenCvCameraView.getHeight();
        
        // Safety check for division by zero
        if (viewWidth == 0 || viewHeight == 0 || mFrameWidth == 0 || mFrameHeight == 0) return false;

        float frameX = (x / viewWidth) * mFrameWidth;
        float frameY = (y / viewHeight) * mFrameHeight;

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                mSelectedPointIndex = -1;
                float minD = TOUCH_THRESHOLD;
                
                for (int i = 0; i < mCalibrationPoints.size(); i++) {
                    PointF p = mCalibrationPoints.get(i);
                    float screenPX = (p.x / mFrameWidth) * viewWidth;
                    float screenPY = (p.y / mFrameHeight) * viewHeight;
                    
                    float d = (float) Math.sqrt(Math.pow(x - screenPX, 2) + Math.pow(y - screenPY, 2));
                    if (d < minD) {
                        minD = d;
                        mSelectedPointIndex = i;
                    }
                }
                
                if (mSelectedPointIndex == -1 && mCalibrationPoints.size() < 4) {
                    mCalibrationPoints.add(new PointF(frameX, frameY));
                    updateNativePreview();
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (mSelectedPointIndex != -1) {
                    mCalibrationPoints.set(mSelectedPointIndex, new PointF(frameX, frameY));
                    updateNativePreview();
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mSelectedPointIndex = -1;
                return true;
        }
        return false;
    }

    private void updateNativePreview() {
        float[] pts = new float[mCalibrationPoints.size() * 2];
        for (int i = 0; i < mCalibrationPoints.size(); i++) {
            pts[i*2] = mCalibrationPoints.get(i).x;
            pts[i*2+1] = mCalibrationPoints.get(i).y;
        }
        setPreviewPointsNative(pts);
        
        // Handle Button Visibility
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mBtnConfirm.setVisibility(mCalibrationPoints.size() == 4 ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void showPerspectiveInputDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Calibration Dimensions");
        builder.setMessage("Enter the real dimensions of the trapezoid on the ground:");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 20, 60, 20);

        final EditText inputWidth = new EditText(this);
        inputWidth.setHint("Width (meters)");
        inputWidth.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(inputWidth);

        final EditText inputHeight = new EditText(this);
        inputHeight.setHint("Length (meters)");
        inputHeight.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(inputHeight);

        builder.setView(layout);

        builder.setPositiveButton("Apply", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                String w = inputWidth.getText().toString();
                String h = inputHeight.getText().toString();
                if (!w.isEmpty() && !h.isEmpty()) {
                    float width = Float.parseFloat(w);
                    float height = Float.parseFloat(h);
                    
                    float[] pts = new float[8];
                    for (int i = 0; i < 4; i++) {
                        pts[i*2] = mCalibrationPoints.get(i).x;
                        pts[i*2+1] = mCalibrationPoints.get(i).y;
                    }
                    setCalibrationNative(pts, width, height);
                    Toast.makeText(MainActivity.this, "Calibration Applied!", Toast.LENGTH_SHORT).show();
                }
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    @Override
    public Mat onCameraFrame(CameraBridgeViewBase.CvCameraViewFrame inputFrame) {
        Mat rgbaFrame = inputFrame.rgba();
        final double calculatedSpeed = processFrameNative(rgbaFrame.getNativeObjAddr());

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (calculatedSpeed >= 0.0) {
                    mSpeedDisplayTextView.setText(String.format("Estimated Speed: %.1f km/h", calculatedSpeed));
                } else {
                    mSpeedDisplayTextView.setText("Scanning for Movement...");
                }
            }
        });

        return rgbaFrame;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mOpenCvCameraView != null) mOpenCvCameraView.disableView();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mOpenCvCameraView != null) mOpenCvCameraView.disableView();
    }
}
