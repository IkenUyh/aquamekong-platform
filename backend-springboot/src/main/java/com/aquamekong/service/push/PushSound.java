package com.aquamekong.service.push;

/**
 * Giọng đọc của thông báo trên app Android. Mỗi giá trị là một notification channel do app tạo sẵn
 * (frontend/src/push/pushDevice.ts), gắn file frontend/android/app/src/main/res/raw/&lt;channelId&gt;.ogg.
 * Android 8 trở lên khoá âm thanh vào channel lúc tạo: muốn đổi file thì đổi cả channelId.
 */
public enum PushSound {
    /** Số đo mới vượt ngưỡng mặn: đừng lấy nước sông vào ruộng */
    CANH_BAO_MAN("canh_bao_man"),
    /** Dự báo sắp vượt ngưỡng: trữ nước ngọt */
    NGUY_CO_MAN("nguy_co_man"),
    /** Độ mặn đã giảm về dưới ngưỡng: lấy nước được */
    MAN_THAP("man_thap"),
    /** Kế hoạch lấy nước của ruộng đổi */
    KE_HOACH_DOI("ke_hoach_doi");

    private final String channelId;

    PushSound(String channelId) {
        this.channelId = channelId;
    }

    public String channelId() {
        return channelId;
    }
}
