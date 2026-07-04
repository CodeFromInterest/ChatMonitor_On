package com.example.chatmonitor;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * 存储不同应用的控件识别规则。
 * 你可以在这里扩展更多应用。
 */
public class AppConfig {

    private static final String TAG = "AppConfig";

    /**
     * 获取指定包名对应的消息列表容器 ID（如 RecyclerView 的 resource-id）。
     * 如果未配置，返回 null 则回退到全文本遍历。
     */
    public static String getMessageListContainerId(String packageName) {
        switch (packageName) {
            case "com.tencent.mm":        // 微信
                return "com.tencent.mm:id/chatting_content_list";  // 示例ID，需根据版本调整
            case "com.tencent.mobileqq":  // QQ
                return "com.tencent.mobileqq:id/recyclerView";     // 示例ID
            case "org.telegram.messenger": // Telegram
                return "org.telegram.messenger:id/chat_list";      // 示例ID
            default:
                return null;
        }
    }

    /**
     * 获取容器内每条消息的文本控件的 ID。
     * 如果返回 null，则尝试获取该容器下所有 TextView 的文本。
     */
    public static String getMessageTextId(String packageName) {
        switch (packageName) {
            case "com.tencent.mm":
                return "com.tencent.mm:id/chatting_item_content";  // 示例ID
            case "com.tencent.mobileqq":
                return "com.tencent.mobileqq:id/textView";         // 示例ID
            default:
                return null;
        }
    }

    /**
     * 是否采用严格模式：只提取指定 ID 的控件文本。
     * 如果为 false，则提取容器下所有可见文本（仍优于全树遍历）。
     */
    public static boolean isStrictMode(String packageName) {
        // 默认全部使用严格模式
        return true;
    }
}