package com.example.chatmonitor;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity implements AppUtils.LogCallback {

    private EditText etPackage, etGroup, etIp, etPort;
    private Button btnSavePackage, btnSaveGroup, btnSaveTcp, btnTcpToggle;
    private TextView tvLog;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean tcpRunning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        AppUtils.setLogCallback(this);

        etPackage = findViewById(R.id.et_package_name);
        btnSavePackage = findViewById(R.id.btn_save_package);
        etGroup = findViewById(R.id.et_group_name);
        btnSaveGroup = findViewById(R.id.btn_save_group);
        etIp = findViewById(R.id.et_tcp_ip);
        etPort = findViewById(R.id.et_tcp_port);
        btnSaveTcp = findViewById(R.id.btn_save_tcp);
        btnTcpToggle = findViewById(R.id.btn_tcp_toggle);
        tvLog = findViewById(R.id.tv_log);

        loadConfig();

        btnSavePackage.setOnClickListener(v -> {
            String pkg = etPackage.getText().toString().trim();
            if (pkg.isEmpty()) { Toast.makeText(this, "请输入包名", Toast.LENGTH_SHORT).show(); return; }
            AppUtils.saveTargetPackage(this, pkg);
            Toast.makeText(this, "包名已保存", Toast.LENGTH_SHORT).show();
            AppUtils.appendLog("[配置] 目标包名: " + pkg);
        });

        btnSaveGroup.setOnClickListener(v -> {
            String group = etGroup.getText().toString().trim();
            if (group.isEmpty()) { Toast.makeText(this, "请输入群名", Toast.LENGTH_SHORT).show(); return; }
            FileStorageHelper.saveGroupName(this, group);
            Toast.makeText(this, "群名已保存", Toast.LENGTH_SHORT).show();
            AppUtils.appendLog("[配置] 监控群名: " + group);
        });

        btnSaveTcp.setOnClickListener(v -> {
            String ip = etIp.getText().toString().trim();
            String portStr = etPort.getText().toString().trim();
            if (ip.isEmpty() || portStr.isEmpty()) {
                Toast.makeText(this, "请填写IP和端口", Toast.LENGTH_SHORT).show(); return;
            }
            int port = Integer.parseInt(portStr);
            AppUtils.saveTcpConfig(this, ip, port);
            Toast.makeText(this, "TCP配置已保存", Toast.LENGTH_SHORT).show();
            AppUtils.appendLog("[配置] TCP目标: " + ip + ":" + port);
        });

        btnTcpToggle.setOnClickListener(v -> {
            if (!tcpRunning) {
                String ip = etIp.getText().toString().trim();
                String portStr = etPort.getText().toString().trim();
                if (ip.isEmpty() || portStr.isEmpty()) {
                    Toast.makeText(this, "请先保存TCP设置", Toast.LENGTH_SHORT).show(); return;
                }
                int port = Integer.parseInt(portStr);
                Intent service = new Intent(this, TcpClientService.class);
                service.putExtra("server_ip", ip);
                service.putExtra("server_port", port);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(service);
                } else {
                    startService(service);
                }
                tcpRunning = true;
                updateTcpUi();
                AppUtils.appendLog("[系统] TCP服务已启动");
            } else {
                stopService(new Intent(this, TcpClientService.class));
                tcpRunning = false;
                updateTcpUi();
                AppUtils.appendLog("[系统] TCP服务已停止");
            }
        });

        checkAndEnableAccessibility();
    }

    private void updateTcpUi() {
        if (tcpRunning) {
            btnTcpToggle.setText("停止TCP服务");
            btnSaveTcp.setEnabled(false);
            etIp.setEnabled(false);
            etPort.setEnabled(false);
        } else {
            btnTcpToggle.setText("启动TCP服务");
            btnSaveTcp.setEnabled(true);
            etIp.setEnabled(true);
            etPort.setEnabled(true);
        }
    }

    private void loadConfig() {
        etPackage.setText(AppUtils.getTargetPackage(this));
        etGroup.setText(FileStorageHelper.loadGroupName(this));
        etIp.setText(AppUtils.getTcpIp(this));
        int port = AppUtils.getTcpPort(this);
        if (port > 0) etPort.setText(String.valueOf(port));
    }

    // ... 其他方法保持不变 ...

    /**
     * 检查并尝试开启无障碍服务（支持root自动开启）
     */
    private void checkAndEnableAccessibility() {
        String serviceName = getPackageName() + "/" + ChatMonitorService.class.getCanonicalName();
        boolean isEnabled = isAccessibilityServiceEnabled(serviceName);

        if (isEnabled) {
            AppUtils.appendLog("[系统] 无障碍服务已开启");
            return;
        }

        // 尝试用root权限开启
        if (RootUtils.isDeviceRooted()) {
            AppUtils.appendLog("[系统] 检测到Root权限，尝试自动开启无障碍服务...");
            boolean success = RootUtils.enableAccessibilityServiceWithRoot(this);
            if (success) {
                AppUtils.appendLog("[系统] 已通过Root权限自动开启无障碍服务！");
                Toast.makeText(this, "无障碍服务已自动开启", Toast.LENGTH_LONG).show();
                // 重新检查一下
                return;
            } else {
                AppUtils.appendLog("[系统] Root自动开启失败，请手动开启");
            }
        }

        // 如果root不可用或开启失败，弹出提示手动开启
        new AlertDialog.Builder(this)
                .setTitle("需要开启无障碍服务")
                .setMessage("请前往设置 > 无障碍 > 已安装的应用，找到本应用并开启服务，否则无法监控消息。")
                .setPositiveButton("前往设置", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("稍后", null)
                .show();
    }

    private boolean isAccessibilityServiceEnabled(String serviceName) {
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
            if (enabled == 1) {
                String services = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                return services != null && services.contains(serviceName);
            }
        } catch (Settings.SettingNotFoundException ignored) {}
        return false;
    }

    @Override
    public void onNewLog(String log) {
        mainHandler.post(() -> {
            tvLog.append(log + "\n");
            // 安全滚动：先检查 Layout 是否可用
            if (tvLog.getLayout() != null) {
                int scrollAmount = tvLog.getLayout().getLineTop(tvLog.getLineCount()) - tvLog.getHeight();
                if (scrollAmount > 0) {
                    tvLog.scrollTo(0, scrollAmount);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AppUtils.setLogCallback(null);
        if (tcpRunning) {
            stopService(new Intent(this, TcpClientService.class));
        }
    }
}