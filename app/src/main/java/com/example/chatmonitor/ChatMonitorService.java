package com.example.chatmonitor;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ChatMonitorService extends AccessibilityService {

    private static final String TAG = "ChatMonitor";

    private String targetPackage = "";
    private String targetGroupName = "";
    private boolean isMonitoring = false;
    private Set<String> knownMessages = new LinkedHashSet<>();
    private Handler mainHandler;

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());
        targetGroupName = FileStorageHelper.loadGroupName(this);
        targetPackage = AppUtils.getTargetPackage(this);
        Log.d(TAG, "服务创建，目标包名=" + targetPackage + "，群名=" + targetGroupName);
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        AccessibilityServiceInfo info = getServiceInfo();
        if (targetPackage != null && !targetPackage.isEmpty()) {
            info.packageNames = new String[]{targetPackage};
            Log.d(TAG, "仅监听应用: " + targetPackage);
        } else {
            info.packageNames = null;
            Log.w(TAG, "未设置目标包名，将监听所有应用，可能影响性能");
        }
        setServiceInfo(info);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        if (!targetPackage.isEmpty() && !targetPackage.equals(pkg)) {
            return;
        }

        int eventType = event.getEventType();

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            handleWindowStateChanged();
        }

        if (isMonitoring &&
                (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                        eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED)) {
            handleContentChanged();
        }
    }

    private void handleWindowStateChanged() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        boolean found = containsTextRecursive(root, targetGroupName);
        if (found) {
            if (!isMonitoring) {
                isMonitoring = true;
                Log.d(TAG, "进入目标群聊: " + targetGroupName);
                AppUtils.appendLog("[监控] 已进入群聊: " + targetGroupName);
            }
        } else {
            if (isMonitoring) {
                isMonitoring = false;
                Log.d(TAG, "离开目标群聊: " + targetGroupName);
                AppUtils.appendLog("[监控] 已离开群聊");
            }
        }
    }

    private boolean containsTextRecursive(AccessibilityNodeInfo node, String text) {
        if (node == null || text == null || text.isEmpty()) return false;
        if (node.getText() != null && node.getText().toString().contains(text)) {
            return true;
        }
        if (node.getContentDescription() != null &&
                node.getContentDescription().toString().contains(text)) {
            return true;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                if (containsTextRecursive(child, text)) {
                    child.recycle();
                    return true;
                }
                child.recycle();
            }
        }
        return false;
    }

    // ==================== 消息提取核心 ====================

    private void handleContentChanged() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        String pkg = AppUtils.getTargetPackage(this);
        List<String> newMessages = extractMessagesByConfig(root, pkg);

        // 如果精准提取无结果，不进行任何操作
        if (newMessages.isEmpty()) {
            Log.d(TAG, "本次未提取到消息");
            return;
        }

        for (String text : newMessages) {
            // --- 内联提取纯消息内容 ---
            String cleanText = text;
            if (text != null && text.contains("\n")) {
                String[] lines = text.split("\n");
                // 假设格式固定为：第1行昵称，第2行内容，第3行状态
                if (lines.length >= 3) {
                    // 去掉第一行（昵称）和最后一行（状态）
                    StringBuilder sb = new StringBuilder();
                    for (int i = 1; i < lines.length - 1; i++) {
                        if (!lines[i].contains("已收到 于") && lines[i] != "图片") {
                            sb.append(lines[i]);
                        }
                    }
//                    Log.d(TAG,sb);
                    String content = sb.toString().trim();
                    if (!content.isEmpty() && !content.startsWith("已收到")) {
                        cleanText = content;
                    }
                }
            }
            // ---------------------------

            if (cleanText.length() >= 2 && !knownMessages.contains(cleanText)) {
                knownMessages.add(cleanText);

                String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                        Locale.getDefault()).format(new Date());
                String record = "[" + timestamp + "] " + text;

                Log.d(TAG, "新消息: " + record);
                AppUtils.appendLog("[清洗干净的消息]：" + cleanText);

                FileStorageHelper.appendMessage(this, targetGroupName, record);

                Intent intent = new Intent("com.example.chatmonitor.TCP_SEND");
                intent.putExtra("message", record);
                sendBroadcast(intent);

                if (knownMessages.size() > 100) {
                    // 删除最早加入的一条消息（队列头部）
                    Iterator<String> it = knownMessages.iterator();
                    if (it.hasNext()) {
                        it.next();
                        it.remove();
                    }
                }
            }
//            else {
//                Log.d(TAG,"虽然检测到窗口变化，但是似乎不是新信息：" +" " + text);
//                AppUtils.appendLog("[清洗干净的消息]：" + cleanText);
//            }
        }

    }

    /**
     * 精准提取消息文本：
     * 1. 优先使用 AppConfig 中配置的容器 ID / 文本 ID
     * 2. 若未配置，自动按类名寻找 RecyclerView / ListView，找到后立即提取文本
     */
    private List<String> extractMessagesByConfig(AccessibilityNodeInfo root, String packageName) {
        List<String> messages = new ArrayList<>();

        // 第一优先：自定义资源 ID
        String containerId = AppConfig.getMessageListContainerId(packageName);
        if (containerId != null) {
            List<AccessibilityNodeInfo> containers = root.findAccessibilityNodeInfosByViewId(containerId);
            if (containers != null && !containers.isEmpty()) {
                AccessibilityNodeInfo listContainer = containers.get(0);
                String textId = AppConfig.getMessageTextId(packageName);
                if (textId != null) {
                    List<AccessibilityNodeInfo> textNodes = listContainer.findAccessibilityNodeInfosByViewId(textId);
                    if (textNodes != null) {
                        for (AccessibilityNodeInfo node : textNodes) {
                            String msg = safeGetText(node);
                            if (msg != null && msg.length() > 0) messages.add(msg);
                            node.recycle();
                        }
                    }
                } else {
                    messages.addAll(collectTextFromChildren(listContainer));
                }
                listContainer.recycle();
                return messages;
            }
        }

        // 第二优先：按类名自动查找 RecyclerView，找不到再找 ListView
        collectMessagesFromClassName(root, "androidx.recyclerview.widget.RecyclerView", messages);
        if (messages.isEmpty()) {
            collectMessagesFromClassName(root, "android.widget.ListView", messages);
        }

        return messages;
    }

    /**
     * 递归查找指定类名的节点，找到后立即提取其内部所有文本（不缓存节点）
     */
    private void collectMessagesFromClassName(AccessibilityNodeInfo parent, String className,
                                              List<String> outMessages) {
        if (parent == null || className == null) return;

        String nodeClass = parent.getClassName() != null ? parent.getClassName().toString() : "";
        if (className.equals(nodeClass)) {
            // 找到目标列表控件，立刻提取子控件文本
            List<String> texts = collectTextFromChildren(parent);
            outMessages.addAll(texts);
            Log.d(TAG, "精准提取: 找到 " + className + "，提取到 " + texts.size() + " 条消息");
            return; // 不再深入子节点
        }

        // 没找到，继续遍历子节点
        for (int i = 0; i < parent.getChildCount(); i++) {
            AccessibilityNodeInfo child = parent.getChild(i);
            if (child != null) {
                collectMessagesFromClassName(child, className, outMessages);
                child.recycle();
            }
        }
    }

    /**
     * 递归收集某个节点下所有可见文本（所有控件，不区分 TextView 或 ViewGroup）
     */
    private List<String> collectTextFromChildren(AccessibilityNodeInfo parent) {
        List<String> texts = new ArrayList<>();
        if (parent == null) return texts;

        for (int i = 0; i < parent.getChildCount(); i++) {
            AccessibilityNodeInfo child = parent.getChild(i);
            if (child == null) continue;

            // 统一提取 text 或 contentDescription（优先 text）
            String content = safeGetText(child);
            if (content != null && !texts.contains(content)) {
                texts.add(content);
            }

            // 递归子控件
            texts.addAll(collectTextFromChildren(child));
            child.recycle();
        }
        return texts;
    }

    /**
     * 安全获取节点文本（优先 getText()，其次 getContentDescription()）
     */
    private String safeGetText(AccessibilityNodeInfo node) {
        if (node.getText() != null && node.getText().length() > 0)
            return node.getText().toString();
        if (node.getContentDescription() != null && node.getContentDescription().length() > 0)
            return node.getContentDescription().toString();
        return null;
    }

    // ==================== 配置更新 ====================

    public void updateConfig(String pkg, String group) {
        this.targetPackage = pkg;
        this.targetGroupName = group;
        knownMessages.clear();
        AccessibilityServiceInfo info = getServiceInfo();
        if (pkg != null && !pkg.isEmpty()) {
            info.packageNames = new String[]{pkg};
        } else {
            info.packageNames = null;
        }
        setServiceInfo(info);
        Log.d(TAG, "配置更新：包名=" + pkg + "，群名=" + group);
    }

    @Override
    public void onInterrupt() {
        isMonitoring = false;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isMonitoring = false;
    }
}