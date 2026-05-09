# SpeedTrackerCV

SpeedTrackerCV is an advanced Android application for real-time and offline video-based vehicle speed estimation using computer vision and homography transformation. It combines a Java-based Android UI with a high-performance C++ backend powered by OpenCV 4.12.0, featuring frame-level motion analysis, perspective correction, and intelligent edge-clipping detection.

## Features

### Core Speed Estimation
- **Live Speed Tracking**: Real-time vehicle detection and speed estimation from device camera feed.
- **Video Testing Mode**: Load and analyze pre-recorded video files (MP4, MOV, etc.) for offline testing and validation.
- **Planar Homography Calibration**: 4-point perspective transformation to correct for camera tilt and depth distortion, converting image-plane coordinates to real-world meters.

### Advanced Calibration & Hardware Support
- **Camera Presets**: Pre-configured profiles for specific device hardware (e.g., iPhone 13 Pro) that automatically populate focal length and sensor dimensions for improved accuracy.
- **Camera Intrinsics Configuration**: Manual or preset-based focal length and sensor dimension input to enable accurate metric scale conversion from pixels.
- **Interactive Calibration UI**: Drag-and-drop 4-point calibration interface with visual feedback for precise ground-plane region selection.

### Motion Processing & Robustness
- **Frame Differencing**: Pixel-level motion detection via frame-to-frame subtraction.
- **Morphological Operations**: Opening and closing to clean segmentation masks and remove noise.
- **Centroid Tracking**: Sub-pixel centroid extraction from contours for smooth trajectory estimation.
- **Exponential Moving Average (EMA) Smoothing**: Reduces jitter and produces stable speed estimates.
- **Edge Clipping Detection**: Automatically ignores objects entering/exiting frame boundaries to prevent false speed spikes (margin: 20px).
- **Contour Area Filtering**: Minimum area threshold (600 px²) to filter out noise and small artifacts.

### Performance & UI
- **Efficient Frame Delivery**: Uses OpenCV `JavaCamera2View` for optimized Camera2 API integration.
- **Background Processing**: Multi-threaded executor service for non-blocking video I/O and frame decoding.
- **Frame Caching**: Calibration frame caching to support interactive preview updates without re-processing.
- **Persistent UI State**: Maintains calibration across mode switches (live camera ↔ video playback).

## Technical Architecture

### Backend (C++ / JNI)
Located in `app/src/main/cpp/native-lib.cpp`:
- **Preprocessing**: Grayscale conversion, Gaussian blur (5×5 kernel), and frame differencing.
- **Segmentation**: Adaptive thresholding with morphological operations (kernel: 5×5).
- **Feature Extraction**: Connected component analysis, contour detection, and bounding-box edge-clipping validation.
- **Coordinate Transformation**: Perspective transform (homography) using 4 calibration points to convert pixel coordinates to real-world meters.
- **Kinematics**: Distance and velocity calculation using timestamp deltas and world-space centroid positions.
- **State Management**: Persistent variables across frames: `previousFrameGray`, `previousWorldPos`, `homographyMatrix`, `smoothedSpeed`.

#### JNI Methods
- `processFrameNative(long matAddrRgba)` → returns speed in m/s (double)
- `setCalibrationNative(float[] points, float realWidth, float realHeight)` → sets homography from 4 image points
- `setCameraIntrinsicsNative(float f, float sensorWidth, float sensorHeight)` → configures camera parameters
- `setPreviewPointsNative(float[] points)` → updates UI preview overlay
- `resetCalibrationNative()` → clears calibration state

### Frontend (Java / Android)
Located in `app/src/main/java/com/example/speedtrackercv/MainActivity.java`:
- **Activity Lifecycle**: Manages camera permissions (Android 6.0+), camera view lifecycle, and state restoration.
- **Camera Integration**: Wraps `CameraBridgeViewBase` and implements `CvCameraViewListener2` interface.
- **Touch Interaction**: 4-point drag-and-drop calibration on both live preview and video frames.
- **Presets Management**: Dynamic preset selection and application with camera parameter updates.
- **Video Playback**: Background thread decoding and frame-by-frame analysis with handler-based UI updates.
- **UI Components**: Speed display TextView, calibration buttons (Reset/Confirm), Video/Presets buttons, and visual overlays.

## Getting Started

### Prerequisites
- Android device: API 24 (Android 7.0) or higher
- Permissions: Camera, Read/Write Storage

### Installation & Build

1. **Clone or extract the project**:
   ```bash
   git clone https://github.com/sdnr1418/SpeedTrackerCV.git
   cd SpeedTrackerCV
   ```

2. **Download OpenCV Android SDK**:
   - Download [OpenCV 4.12.0 Android SDK](https://github.com/opencv/opencv/releases/tag/4.12.0)
   - Extract to a known location (e.g., `C:/opencv-4.12.0-android-sdk`)
   - Update `app/src/main/cpp/CMakeLists.txt` line 20 to point to your OpenCV installation:
     ```cmake
     set(OpenCV_DIR "path/to/opencv-4.12.0-android-sdk/sdk")
     ```

3. **Build & Deploy**:
   - Open project in Android Studio (2024.1 or later recommended)
   - Sync Gradle and select your target device/emulator
   - Click Build → Run

### Calibration & Usage

1. **Grant Permissions**: Allow camera and storage access when prompted.

2. **Calibration Setup**:
   - **Live Mode**: 
     - Point camera at a flat ground surface with a known rectangular region (e.g., parking space, lane marking).
     - Tap the 4 corners of the region on the live preview (order: top-left → top-right → bottom-right → bottom-left).
     - Click **Confirm**, then enter the real-world width and length in **meters**.
   - **Presets**: 
     - Click **Presets** to select a pre-configured hardware profile (auto-populates sensor intrinsics).
     - Still perform 4-point calibration for your specific viewpoint.

3. **Speed Tracking**:
   - Live camera: Moving vehicles will be highlighted with a green/red bounding box.
   - Speed is displayed in **km/h** in the top-left corner.
   - Red boxes indicate edge-clipping (objects entering/exiting frame); speed is not calculated for these.

4. **Video Testing** (Optional):
   - Click **Load Video** to select a pre-recorded video file.
   - Calibrate and play back frame-by-frame for offline testing.
   - Useful for validation and algorithm tuning.

### Calibration Tips

- **Flatness**: Ensure the calibrated region is as flat as possible (no slopes or curves).
- **Lighting**: Good ambient lighting improves segmentation accuracy.
- **Frame Coverage**: Make the calibrated region occupy 50–80% of the frame for optimal perspective correction.
- **Known Scale**: Use lane markings, parking spaces, or tape to establish precise real-world dimensions.

## Project Structure

```
SpeedTrackerCV/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/example/speedtrackercv/
│   │   │   │   └── MainActivity.java         # Main activity & UI
│   │   │   ├── cpp/
│   │   │   │   ├── native-lib.cpp            # Core CV & JNI implementation
│   │   │   │   └── CMakeLists.txt            # NDK build config
│   │   │   └── res/
│   │   │       ├── layout/activity_main.xml  # UI layout
│   │   │       ├── values/strings.xml        # String resources
│   │   │       └── drawable/                 # App icons
│   ├── build.gradle.kts                      # App-level build config
│   └── ...
├── sdk/
│   ├── java/                                 # OpenCV Android SDK Java bindings
│   ├── etc/                                  # Haar cascades & licenses
│   ├── build.gradle                          # SDK build config
│   └── libcxx_helper/                        # C++ std lib helper
├── gradle/                                   # Gradle wrapper
├── build.gradle.kts                          # Root build config
├── settings.gradle.kts                       # Project settings
└── README.md                                 # This file
```

## Performance Notes

- **Frame Rate**: Processes at camera frame rate (typically 30 fps on modern devices).
- **Latency**: ~50–100ms end-to-end from capture to speed display.
- **Accuracy**: Depends on calibration precision; typical error: ±5–10% for well-calibrated scenes.
- **Memory**: ~80–150 MB runtime (device-dependent).

## Troubleshooting

| Issue | Solution |
|-------|----------|
| OpenCV not loading | Verify OpenCV SDK path in `CMakeLists.txt` and rebuild. |
| Black camera preview | Check camera permissions in Settings; restart app. |
| Incorrect speed readings | Re-calibrate; ensure ground region is flat and well-lit. |
| App crashes on video load | Ensure video format is MP4/MOV; large files may require more RAM. |
| Edge clipping (red box) | Move object away from frame edges; calibrate with larger ROI. |

## Future Enhancements

- Support for multiple objects and lane-specific tracking.
- GPU acceleration via OpenGL for real-time performance on lower-end devices.
- Kalman filtering for smoother trajectory estimation.
- Automatic calibration via ArUco markers.
- Export speed logs to CSV/JSON for analysis.

## License & Attribution

SpeedTrackerCV uses the **OpenCV Android SDK** (Apache 2.0 license). See `sdk/etc/licenses/` for full attribution and third-party licenses.

## Contact

For questions or issues, please open a GitHub issue at [github.com/sdnr1418/SpeedTrackerCV](https://github.com/sdnr1418/SpeedTrackerCV).
