package vn.aquamekong.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createAlertChannel();
    }

    /**
     * Kênh mặc định cho thông báo FCM (meta-data default_notification_channel_id trong manifest).
     * Thiếu kênh này thì Firebase dùng kênh "Miscellaneous" mức thường, không hiện popup.
     * Tạo lại mỗi lần mở app không sao: Android giữ nguyên kênh đã có và lựa chọn của người dùng.
     */
    private void createAlertChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel channel = new NotificationChannel(
                getString(R.string.notification_channel_id),
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(getString(R.string.notification_channel_description));
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(channel);
    }
}
