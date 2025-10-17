#ifndef YOLO_H
#define YOLO_H

#include <opencv2/core/core.hpp>
#include <net.h>
#include <chrono>

struct Object
{
    cv::Rect_<float> rect;
    int label;
    float prob;
};

struct GridAndStride
{
    int grid0;
    int grid1;
    int stride;
};

enum FatigueStatus {
    NORMAL = 0,
    FATIGUE_WARNING = 1,
    YAWN_WARNING = 2
};

class Yolo
{
public:
    Yolo();

    int load(const char* modeltype, int target_size, const float* mean_vals, const float* norm_vals, bool use_gpu = false);
    int load(AAssetManager* mgr, const char* modeltype, int target_size, const float* mean_vals, const float* norm_vals, bool use_gpu = false);
    int detect(const cv::Mat& rgb, std::vector<Object>& objects);
    FatigueStatus draw(cv::Mat& rgb, const std::vector<Object>& objects);
    void set_thresholds(float prob, float iou);

private:
    ncnn::Net yolo;
    int target_size;
    float mean_vals[3];
    float norm_vals[3];
    float prob_threshold;
    float nms_threshold;
    ncnn::UnlockedPoolAllocator blob_pool_allocator;
    ncnn::PoolAllocator workspace_pool_allocator;

    int blink_count_this_minute;
    std::chrono::steady_clock::time_point minute_start_time;
    bool last_frame_had_closed_eye;

    // Fatigue detection
    std::chrono::steady_clock::time_point eye_close_start_time;
    bool is_eye_closed;
    bool show_fatigue_warning;

    // Yawn detection
    std::chrono::steady_clock::time_point mouth_open_start_time;
    bool is_mouth_open;
    bool show_yawn_warning;

    void updateBlinkCount(const std::vector<Object>& objects);
    void checkAndResetMinute();
    FatigueStatus updateFatigueStatus(const std::vector<Object>& objects);
};

#endif // YOLO_H
