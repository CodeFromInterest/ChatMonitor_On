package com.example.chatmonitor;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

public class AppUtils {

    private static final String TAG = "AppUtils";
    private static final String PREF_NAME = "chat_monitor_prefs";
    private static final String KEY_TCP_IP = "tcp_ip";
    private static final String KEY_TCP_PORT = "tcp_port";
    private static final String KEY_TARGET_PACKAGE = "target_package";

    private static LogCallback logCallback;

    public interface LogCallback {
        void onNewLog(String log);
    }

    public static void setLogCallback(LogCallback callback) {
        logCallback = callback;
    }

    public static void appendLog(String message) {
        Log.d(TAG, message);
        if (logCallback != null) {
            logCallback.onNewLog(message);
        }
    }

    // ========== TCP配置存储 ==========
    public static void saveTcpConfig(Context context, String ip, int port) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_TCP_IP, ip)
                .putInt(KEY_TCP_PORT, port)
                .apply();
        Log.d(TAG, "TCP配置已保存: " + ip + ":" + port);
    }

    public static String getTcpIp(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TCP_IP, "");
    }

    public static int getTcpPort(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_TCP_PORT, 0);
    }

    // ========== 目标应用包名存储 ==========
    public static void saveTargetPackage(Context context, String pkg) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_TARGET_PACKAGE, pkg).apply();
        Log.d(TAG, "目标包名已保存: " + pkg);
    }

    public static String getTargetPackage(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TARGET_PACKAGE, "");
    }
}