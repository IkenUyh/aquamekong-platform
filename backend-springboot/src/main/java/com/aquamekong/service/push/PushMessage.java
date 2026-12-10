package com.aquamekong.service.push;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * Nội dung một thông báo.
 *
 * @param url   đường dẫn trong app mở ra khi bấm vào thông báo (vd. /alerts)
 * @param tag   thông báo cùng tag thay thế nhau trên máy, không xếp chồng
 * @param sound giọng đọc trên app Android; null là tiếng mặc định của máy. Web Push không dùng.
 */
public record PushMessage(String title, String body, String url, String tag, @JsonIgnore PushSound sound) {

    public PushMessage(String title, String body, String url, String tag) {
        this(title, body, url, tag, null);
    }
}
