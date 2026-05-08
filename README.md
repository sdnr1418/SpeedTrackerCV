# SpeedTrackerCV

SpeedTrackerCV is an Android computer-vision app that estimates the speed of a moving object from a live camera feed. The project uses classical image processing and geometry rather than AI: the app detects motion in successive frames, tracks the object centroid, and converts pixel motion into real-world speed after a manual perspective calibration.

This repository is organized as a two-module Android project:

- `app/` contains the Android UI, camera preview, calibration controls, and JNI bridge.
- `sdk/` contains the bundled OpenCV Android library used by the app.

## Features

- Real-time camera preview with OpenCV.
- Manual 4-point calibration for a planar ground region.
- Perspective transformation to map image coordinates into real-world dimensions.
- Native C++ motion detection and speed estimation.
- On-screen bounding box and speed readout.
- Touch interaction to add, move, and reset calibration points.

## How it works

The pipeline implemented in this project is based on classical computer vision:

1. Capture live frames from the device camera.
2. Convert each frame to grayscale and blur it to reduce noise.
3. Compute frame-to-frame difference to isolate motion.
4. Apply thresholding and morphology to clean the motion mask.
5. Find the largest moving contour and compute its centroid.
6. If the scene has been calibrated, transform the centroid into world coordinates using a homography.
7. Estimate speed from the change in world position over time and display the result in km/h.

## Requirements

- Android Studio Ladybug or newer.
- Android NDK and CMake installed through the SDK Manager.
- A physical Android device with a camera.
- OpenCV 4.12.0, which is already included in the repository through the `sdk/` module.

## Project Setup

The project is already configured as a Gradle multi-module build:

- `:app` is the Android application.
- `:sdk` is the OpenCV library module included with the repo.

The native build in `app/src/main/cpp/CMakeLists.txt` currently points `OpenCV_DIR` to a local path:

```cmake
set(OpenCV_DIR "C:/opencv-4.12.0-android-sdk/OpenCV-android-sdk/sdk/native/jni")
```

If your OpenCV SDK is installed somewhere else, update that path before building.

### Build and Run

1. Open the project in Android Studio.
2. Make sure the NDK and CMake versions required by the project are installed.
3. Sync Gradle.
4. Connect a physical Android device and enable USB debugging.
5. Run the `app` configuration from Android Studio.

## Using the App

1. Grant camera permission when prompted.
2. Tap on the camera preview to place up to four calibration points.
3. Drag any placed point to refine the calibration shape.
4. Press **Confirm** when all four points are in place.
5. Enter the real-world width and length of the ground region in the dialog.
6. After calibration, the app will estimate and display the target speed.
7. Press **Reset** to clear the calibration and start over.

## Calibration Notes

Accuracy depends on the quality of the perspective calibration.

- The four selected points should form the visible trapezoid or rectangular region on the ground plane.
- The real-world width and length should match the actual dimensions of that plane.
- The app tracks the largest motion region it sees, so background motion and unstable camera handling can affect results.

## Implementation Details

The core logic lives in these files:

- [MainActivity.java](app/src/main/java/com/example/speedtrackercv/MainActivity.java) handles camera setup, touch interaction, and the calibration dialog.
- [native-lib.cpp](app/src/main/cpp/native-lib.cpp) performs preprocessing, contour extraction, homography mapping, and speed estimation.
- [activity_main.xml](app/src/main/res/layout/activity_main.xml) defines the camera preview, speed text, and calibration controls.

## Limitations

- The app estimates the speed of the dominant moving contour, not a classified vehicle.
- Camera shake, poor lighting, and moving backgrounds can reduce accuracy.
- Results are only as good as the calibration measurements entered by the user.

## License

This project is intended for educational and academic use. Add a license here if you plan to distribute it publicly.
