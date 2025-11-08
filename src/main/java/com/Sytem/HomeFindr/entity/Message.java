package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "messages")
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 1000)
    private String content;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MessageType type;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(nullable = false)
    private boolean isRead;

    public enum MessageType {
        PRIVATE, GROUP, SYSTEM
    }

    // Helper method to check if message is from current user
    public boolean isFromUser(Long userId) {
        return this.sender != null && this.sender.getId().equals(userId);
    }

    // Helper method to get the other user in conversation
    public User getOtherUser(Long currentUserId) {
        if (sender.getId().equals(currentUserId)) {
            return receiver;
        } else {
            return sender;
        }
    }

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
        if (type == null) {
            type = MessageType.PRIVATE;
        }
    }

    @Override
    public String toString() {
        return "Message{" +
                "id=" + id +
                ", content='" + content + '\'' +
                ", sender=" + (sender != null ? sender.getEmail() : "null") +
                ", receiver=" + (receiver != null ? receiver.getEmail() : "null") +
                ", type=" + type +
                ", timestamp=" + timestamp +
                ", isRead=" + isRead +
                '}';
    }
}