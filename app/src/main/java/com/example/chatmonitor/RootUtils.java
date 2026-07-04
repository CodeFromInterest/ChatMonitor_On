package com.example.chatmonitor;

import android.util.Log;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;

public class RootUtils {

    private static final String TAG = "RootUtils";

    /**
     * 执行需要root权限的命令
     * @return true表示执行成功
     */
    public static boolean runRootCommand(String command) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(process.getOutputStream());
            os.writeBytes(command + "\n");
            os.writeBytes("exit\n");
            os.flush();
            int exitCode = process.waitFor();
            Log.d(TAG, "Root command: " + command + ", exit=" + exitCode);
            return exitCode == 0;
        } catch (Exception e) {
            Log.e(TAG, "Root command failed: " + e.getMessage());
            return false;
        } finally {
            if (process != null) process.destroy();
        }
    }

    /**
     * 执行root命令并返回结果
     */
    public static String runRootCommandWithOutput(String command) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(process.getOutputStream());
            os.writeBytes(command + "\n");
            os.writeBytes("exit\n");
            os.flush();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
            process.waitFor();
            return output.toString().trim();
        } catch (Exception e) {
            Log.e(TAG, "Root output failed: " + e.getMessage());
            return "";
        } finally {
            if (process != null) process.destroy();
        }
    }

    /**
     * 检测设备是否已root
     */
    public static boolean isDeviceRooted() {
        return runRootCommand("id") && runRootCommand("echo test");
    }

    /**
     * 用root权限直接开启本应用的无障碍服务
     * @param context 上下文
     * @return true表示开启成功
     */
    public static boolean enableAccessibilityServiceWithRoot(android.content.Context context) {
        String serviceName = context.getPackageName() + "/" +
                ChatMonitorService.class.getCanonicalName();

        // 1. 先读取当前已经开启的服务列表
        String currentServices = runRootCommandWithOutput(
                "settings get secure enabled_accessibility_services");
        Log.d(TAG, "Current accessibility services: " + currentServices);

        // 2. 如果列表为空或为"null"，直接用本服务覆盖
        if (currentServices.isEmpty() || "null".equalsIgnoreCase(currentServices)) {
            runRootCommand("settings put secure enabled_accessibility_services " + serviceName);
        } else if (!currentServices.contains(serviceName)) {
            // 追加本服务（用冒号分隔）
            String newServices = currentServices + ":" + serviceName;
            runRootCommand("settings put secure enabled_accessibility_services " + newServices);

            String updated = newServices.replace(serviceName, "")
                    .replace("::", ":")   // 避免连续冒号
                    .replaceAll("^:|:$", ""); // 去掉首尾多余的冒号
            runRootCommand("settings put secure enabled_accessibility_services " + updated);

            runRootCommand("settings put secure enabled_accessibility_services " + newServices);
        }

        // 3. 确保无障碍总开关是打开的
        runRootCommand("settings put secure accessibility_enabled 1");


        // 4. 验证是否成功
        String afterServices = runRootCommandWithOutput(
                "settings get secure enabled_accessibility_services");
        Log.d(TAG, "After enable, services: " + afterServices);
        return afterServices != null && afterServices.contains(serviceName);
    }
}