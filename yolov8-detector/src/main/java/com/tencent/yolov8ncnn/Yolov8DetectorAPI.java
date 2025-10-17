package com.tencent.yolov8ncnn;

import android.content.Context;
import android.content.res.AssetManager;
import android.view.Surface;

/**
 * YOLOv8 物件偵測 API - 供外部應用程式調用
 * 這是一個簡化的封裝類，提供疲勞檢測和物體偵測功能
 */
public class Yolov8DetectorAPI {

    private final Yolov8Ncnn yolov8ncnn;
    private boolean isInitialized = false;

    /**
     * 模型類型
     */
    public enum ModelType {
        YOLOV8N(0),  // YOLOv8 Nano - 最快但準確度較低
        YOLOV8S(1);  // YOLOv8 Small - 較慢但準確度較高

        private final int id;

        ModelType(int id) {
            this.id = id;
        }

        public int getId() {
            return id;
        }
    }

    /**
     * 運算設備類型
     */
    public enum DeviceType {
        CPU(0),      // CPU 運算
        GPU(1);      // GPU (Vulkan) 運算

        private final int id;

        DeviceType(int id) {
            this.id = id;
        }

        public int getId() {
            return id;
        }
    }

    /**
     * 疲勞狀態
     */
    public enum FatigueStatus {
        NORMAL(0),           // 正常狀態
        FATIGUE_WARNING(1),  // 疲勞警告
        YAWN_WARNING(2);     // 打哈欠警告

        private final int id;

        FatigueStatus(int id) {
            this.id = id;
        }

        public static FatigueStatus fromId(int id) {
            for (FatigueStatus status : values()) {
                if (status.id == id) {
                    return status;
                }
            }
            return NORMAL;
        }
    }

    /**
     * 建立偵測器實例
     */
    public Yolov8DetectorAPI() {
        this.yolov8ncnn = new Yolov8Ncnn();
    }

    /**
     * 初始化模型
     *
     * @param context   應用程式 Context
     * @param modelType 模型類型（YOLOV8N 或 YOLOV8S）
     * @param device    運算設備（CPU 或 GPU）
     * @return 是否初始化成功
     */
    public boolean initialize(Context context, ModelType modelType, DeviceType device) {
        AssetManager assetManager = context.getAssets();
        isInitialized = yolov8ncnn.loadModel(assetManager, modelType.getId(), device.getId());
        return isInitialized;
    }

    /**
     * 初始化模型（使用預設設定：YOLOv8N + CPU）
     *
     * @param context 應用程式 Context
     * @return 是否初始化成功
     */
    public boolean initialize(Context context) {
        return initialize(context, ModelType.YOLOV8N, DeviceType.CPU);
    }

    /**
     * 開啟相機
     *
     * @param facing 0: 後置相機, 1: 前置相機
     * @return 是否開啟成功
     */
    public boolean openCamera(int facing) {
        if (!isInitialized) {
            throw new IllegalStateException("請先調用 initialize() 初始化模型");
        }
        return yolov8ncnn.openCamera(facing);
    }

    /**
     * 開啟前置相機
     *
     * @return 是否開啟成功
     */
    public boolean openFrontCamera() {
        return openCamera(1);
    }

    /**
     * 開啟後置相機
     *
     * @return 是否開啟成功
     */
    public boolean openBackCamera() {
        return openCamera(0);
    }

    /**
     * 關閉相機
     *
     * @return 是否關閉成功
     */
    public boolean closeCamera() {
        return yolov8ncnn.closeCamera();
    }

    /**
     * 設定輸出視窗（用於顯示偵測結果）
     *
     * @param surface SurfaceView 的 Surface
     * @return 是否設定成功
     */
    public boolean setOutputWindow(Surface surface) {
        if (!isInitialized) {
            throw new IllegalStateException("請先調用 initialize() 初始化模型");
        }
        return yolov8ncnn.setOutputWindow(surface);
    }

    /**
     * 設定偵測閾值
     *
     * @param probability 信心度閾值 (0.0 - 1.0)
     * @param iou        IoU 閾值 (0.0 - 1.0)
     * @return 是否設定成功
     */
    public boolean setThresholds(float probability, float iou) {
        if (!isInitialized) {
            throw new IllegalStateException("請先調用 initialize() 初始化模型");
        }
        return yolov8ncnn.setThresholds(probability, iou);
    }

    /**
     * 獲取當前疲勞狀態
     *
     * @return 疲勞狀態
     */
    public FatigueStatus getFatigueStatus() {
        if (!isInitialized) {
            return FatigueStatus.NORMAL;
        }
        int status = yolov8ncnn.getFatigueStatus();
        return FatigueStatus.fromId(status);
    }

    /**
     * 檢查是否已初始化
     *
     * @return 是否已初始化
     */
    public boolean isInitialized() {
        return isInitialized;
    }

    /**
     * 取得原始 Yolov8Ncnn 實例（進階使用）
     *
     * @return Yolov8Ncnn 實例
     */
    public Yolov8Ncnn getNativeInstance() {
        return yolov8ncnn;
    }
}

