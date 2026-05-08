#include <jni.h>
#include <opencv2/opencv.hpp>
#include <chrono>
#include <cmath>
#include <vector>

using namespace cv;
using namespace std;

// ========================================================================
// Global State Variables (Persistent across frame intervals)
// ========================================================================
Mat previousFrameGray;
Point2f previousCentroid(-1, -1);
Point2f previousWorldPos(-1, -1);
long long previousTime = 0;

// Calibration State
Mat homographyMatrix;
bool isCalibrated = false;
vector<Point2f> calibPoints;

extern "C" JNIEXPORT void JNICALL
Java_com_example_speedtrackercv_MainActivity_setCalibrationNative(
        JNIEnv* env,
        jobject thiz,
        jfloatArray points,
        jfloat realWidth,
        jfloat realHeight) {

    jfloat* pts = env->GetFloatArrayElements(points, 0);

    vector<Point2f> srcPoints;
    srcPoints.push_back(Point2f(pts[0], pts[1]));
    srcPoints.push_back(Point2f(pts[2], pts[3]));
    srcPoints.push_back(Point2f(pts[4], pts[5]));
    srcPoints.push_back(Point2f(pts[6], pts[7]));

    calibPoints = srcPoints;

    // Define the destination rectangle (Top-Down Bird's Eye View)
    // Order: Top-Left, Top-Right, Bottom-Right, Bottom-Left
    vector<Point2f> dstPoints;
    dstPoints.push_back(Point2f(0, 0));
    dstPoints.push_back(Point2f(realWidth, 0));
    dstPoints.push_back(Point2f(realWidth, realHeight));
    dstPoints.push_back(Point2f(0, realHeight));

    homographyMatrix = getPerspectiveTransform(srcPoints, dstPoints);
    isCalibrated = true;

    env->ReleaseFloatArrayElements(points, pts, 0);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_speedtrackercv_MainActivity_setPreviewPointsNative(
        JNIEnv* env,
        jobject thiz,
        jfloatArray points) {

    jsize len = env->GetArrayLength(points);
    jfloat* pts = env->GetFloatArrayElements(points, 0);

    calibPoints.clear();
    for (int i = 0; i < len; i += 2) {
        calibPoints.push_back(Point2f(pts[i], pts[i+1]));
    }

    env->ReleaseFloatArrayElements(points, pts, 0);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_speedtrackercv_MainActivity_resetCalibrationNative(
        JNIEnv* env,
        jobject thiz) {
    isCalibrated = false;
    calibPoints.clear();
    homographyMatrix.release();
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_example_speedtrackercv_MainActivity_processFrameNative(
        JNIEnv* env,
        jobject thiz,
        jlong matAddrRgba) {

    // 1. Unpack the memory address passed from the Java camera subsystem
    Mat& currentFrame = *(Mat*)matAddrRgba;
    Mat currentGray, diffImage, binaryMask;
    double currentSpeed = -1.0;

    auto now = chrono::duration_cast<chrono::milliseconds>(
            chrono::system_clock::now().time_since_epoch()).count();

    // ========================================================================
    // 2. Preprocessing Phase
    // ========================================================================
    cvtColor(currentFrame, currentGray, COLOR_RGBA2GRAY);
    blur(currentGray, currentGray, Size(3, 3));

    if (previousFrameGray.empty()) {
        currentGray.copyTo(previousFrameGray);
        previousTime = now;
        return -1.0;
    }

    // ========================================================================
    // 3. Foreground Segmentation Phase
    // ========================================================================
    absdiff(currentGray, previousFrameGray, diffImage);
    threshold(diffImage, binaryMask, 25, 255, THRESH_BINARY);

    // ========================================================================
    // 4. Morphological Refinement Phase
    // ========================================================================
    Mat kernel = getStructuringElement(MORPH_RECT, Size(5, 5));
    morphologyEx(binaryMask, binaryMask, MORPH_CLOSE, kernel);
    morphologyEx(binaryMask, binaryMask, MORPH_OPEN, kernel);

    // ========================================================================
    // 5. Connected Component & Feature Extraction
    // ========================================================================
    vector<vector<Point>> contours;
    findContours(binaryMask, contours, RETR_EXTERNAL, CHAIN_APPROX_SIMPLE);

    int largestContourIdx = -1;
    double maxArea = 0;

    for (size_t i = 0; i < contours.size(); i++) {
        double area = contourArea(contours[i]);
        if (area > maxArea && area > 600) {
            maxArea = area;
            largestContourIdx = i;
        }
    }

    if (largestContourIdx != -1) {
        Moments mu = moments(contours[largestContourIdx]);

        if (mu.m00 > 0) {
            Point2f currentCentroid(mu.m10 / mu.m00, mu.m01 / mu.m00);

            if (isCalibrated) {
                // Transform the image coordinate to real-world meters using Homography
                vector<Point2f> imagePts = {currentCentroid};
                vector<Point2f> worldPts;
                perspectiveTransform(imagePts, worldPts, homographyMatrix);
                Point2f currentWorldPos = worldPts[0];

                if (previousWorldPos.x != -1) {
                    double distMeters = norm(currentWorldPos - previousWorldPos);
                    double deltaTime = (now - previousTime) / 1000.0;

                    if (deltaTime > 0 && distMeters > 0.01) {
                        double velocityMPS = distMeters / deltaTime;
                        currentSpeed = velocityMPS * 3.6; // km/h
                    }
                }
                previousWorldPos = currentWorldPos;
            }

            previousCentroid = currentCentroid;

            // Visualization
            Rect boundingBox = boundingRect(contours[largestContourIdx]);
            rectangle(currentFrame, boundingBox, Scalar(0, 255, 0), 4);
            circle(currentFrame, currentCentroid, 6, Scalar(0, 0, 255), -1);
        }
    } else {
        previousCentroid = Point2f(-1, -1);
        previousWorldPos = Point2f(-1, -1);
    }

    // Draw Calibration Overlay
    if (!calibPoints.empty()) {
        for (size_t i = 0; i < calibPoints.size(); i++) {
            circle(currentFrame, calibPoints[i], 10, Scalar(255, 255, 0), -1);
            line(currentFrame, calibPoints[i], calibPoints[(i + 1) % calibPoints.size()], Scalar(255, 255, 0), 2);
        }
    }

    // ========================================================================
    // 6. Temporal Update Loop
    // ========================================================================
    currentGray.copyTo(previousFrameGray);
    previousTime = now;

    return currentSpeed;
}
