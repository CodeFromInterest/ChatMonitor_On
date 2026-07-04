package com.example.chatmonitor;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class FileStorageHelper {

    private static final String TAG = "FileStorage";
    private static final String PREF_NAME = "chat_monitor_prefs";
    private static final String KEY_GROUP_NAME = "group_name";

    public static void saveGroupName(Context context, String groupName) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_GROUP_NAME, groupName).apply();
        Log.d(TAG, "群名已保存: " + groupName);
    }

    public static String loadGroupName(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_GROUP_NAME, "");
    }

    /**
     * 追加消息到TXT文件
     */
    public static void appendMessage(Context context, String groupName, String message) {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS), "ChatMonitor");
            if (!dir.exists()) {
                dir.mkdirs();
            }

            String dateStr = new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(new Date());
            String fileName = groupName + "_" + dateStr + ".txt";
            File file = new File(dir, fileName);

            BufferedWriter writer = new BufferedWriter(new FileWriter(file, true));
            writer.write(message);
            writer.newLine();
            writer.close();

            Log.d(TAG, "消息已写入: " + file.getAbsolutePath());
        } catch (IOException e) {
            Log.e(TAG, "写入失败: " + e.getMessage());
        }
    }

    /**
     * 加载历史消息用于初始化去重集合
     */
    public static List<String> loadRecentMessages(Context context, String groupName, int limit) {
        List<String> messages = new ArrayList<>();
        try {
            String dateStr = new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(new Date());
            String fileName = groupName + "_" + dateStr + ".txt";
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS), "ChatMonitor");
            File file = new File(dir, fileName);

            if (file.exists()) {
                java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(file));
                String line;
                while ((line = reader.readLine()) != null && messages.size() < limit) {
                    messages.add(line);
                }
                reader.close();
                Log.d(TAG, "加载了 " + messages.size() + " 条历史消息");
            }
        } catch (IOException e) {
            Log.e(TAG, "加载历史消息失败: " + e.getMessage());
        }
        return messages;
    }
}