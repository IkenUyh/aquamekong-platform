package com.aquamekong.entity.bulletin;

import com.aquamekong.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Link chia sẻ chỉ đọc cho bản tin HTX (V23). Chỉ lưu bản băm SHA-256 của token, không lưu token gốc; khi
 * {@code revokedAt != null} thì link không còn mở được nữa.
 */
@Entity
@Table(name = "bulletin_shares")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulletinShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(length = 100)
    private String title;

    @Column(name = "show_field_names", nullable = false)
    @Builder.Default
    private boolean showFieldNames = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }
}
