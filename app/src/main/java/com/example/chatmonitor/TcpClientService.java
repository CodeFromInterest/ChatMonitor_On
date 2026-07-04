package com.example.chatmonitor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.LinkedBlockingQueue;

public class TcpClientService extends Service {

    private static final String TAG = "TcpClient";
    private static final String CHANNEL_ID = "tcp_channel";
    private static final int NOTIFY_ID = 1001;

    private String serverIp;
    private int serverPort;
    private boolean running = false;
    private boolean connected = false;

    private HandlerThread workerThread;
    private Handler workerHandler;
    private Socket socket;
    private OutputStream out;
    private LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>();

    private BroadcastReceiver msgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String msg = intent.getStringExtra("message");
            if (msg != null) {
                queue.offer(msg);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(NOTIFY_ID, buildNotification("TCP服务就绪"));

        workerThread = new HandlerThread("TcpWorker");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());

        IntentFilter filter = new IntentFilter("com.example.chatmonitor.TCP_SEND");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(msgReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(msgReceiver, filter);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            serverIp = intent.getStringExtra("server_ip");
            serverPort = intent.getIntExtra("server_port", 0);
            if (serverIp != null && serverPort > 0) {
                startTcp();
            }
        }
        return START_STICKY;
    }

    private void startTcp() {
        if (running) return;
        running = true;
        workerHandler.post(() -> {
            while (running) {
                try {
                    socket = new Socket();
                    socket.connect(new InetSocketAddress(serverIp, serverPort), 5000);
                    out = socket.getOutputStream();
                    connected = true;
                    Log.d(TAG, "TCP已连接: " + serverIp + ":" + serverPort);
                    updateNotification("TCP已连接 " + serverIp + ":" + serverPort);
                    AppUtils.appendLog("[TCP] 已连接 " + serverIp + ":" + serverPort);

                    while (running && connected) {
                        String msg = queue.poll();
                        if (msg != null) {
                            sendMsg(msg);
                        } else {
                            Thread.sleep(200);
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "TCP异常: " + e.getMessage());
                    connected = false;
                    if (running) {
                        updateNotification("TCP断开，3秒后重连...");
                        AppUtils.appendLog("[TCP] 断开，3秒后重连");
                        try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                    }
                }
            }
            closeSocket();
        });
    }

    private void sendMsg(String msg) {
        if (out == null || socket == null || !socket.isConnected()) {
            queue.offer(msg);
            return;
        }
        try {
            out.write((msg + "\n").getBytes("UTF-8"));
            out.flush();
            Log.d(TAG, "发送成功: " + msg.substring(0, Math.min(msg.length(), 40)));
        } catch (IOException e) {
            Log.e(TAG, "发送失败: " + e.getMessage());
            connected = false;
            queue.offer(msg);
        }
    }

    private void closeSocket() {
        try {
            if (out != null) out.close();
            if (socket != null) socket.close();
        } catch (IOException ignored) {}
        out = null;
        socket = null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "TCP服务", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent i = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("消息转发服务")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIFY_ID, buildNotification(text));
    }

    @Override
    public void onDestroy() {
        running = false;
        connected = false;
        closeSocket();
        workerThread.quitSafely();
        try { unregisterReceiver(msgReceiver); } catch (IllegalArgumentException ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}