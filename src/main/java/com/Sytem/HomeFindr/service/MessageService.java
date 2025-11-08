package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Message;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.MessageRepository;
import com.Sytem.HomeFindr.repository.UserRepository;
import lombok.Getter;
import lombok.Setter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class MessageService {

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Transactional
    public Message sendMessage(Long senderId, Long receiverId, String content) {
        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new IllegalArgumentException("Sender not found"));
        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new IllegalArgumentException("Receiver not found"));

        Message message = Message.builder()
                .content(content)
                .sender(sender)
                .receiver(receiver)
                .type(Message.MessageType.PRIVATE)
                .timestamp(LocalDateTime.now())
                .isRead(false)
                .build();

        Message savedMessage = messageRepository.save(message);

        // Create message DTO for WebSocket
        MessageDTO messageDTO = convertToMessageDTO(savedMessage);

        System.out.println("📤 Sending WebSocket message:");
        System.out.println("  Message DTO: " + messageDTO);
        System.out.println("  From: " + sender.getEmail() + " (ID: " + senderId + ")");
        System.out.println("  To: " + receiver.getEmail() + " (ID: " + receiverId + ")");
        System.out.println("  Content: " + content);

        // Send to receiver via WebSocket
        try {
            messagingTemplate.convertAndSendToUser(
                    receiverId.toString(),
                    "/queue/messages",
                    messageDTO);
            System.out.println("✅ WebSocket message sent to RECEIVER: " + receiverId);
            System.out.println("  Actual destination: /user/" + receiverId + "/queue/messages");
        } catch (Exception e) {
            System.err.println("❌ Failed to send WebSocket message to receiver: " + e.getMessage());
            e.printStackTrace();
        }

        // Also send to sender for real-time update in their own chat
        try {
            messagingTemplate.convertAndSendToUser(
                    senderId.toString(),
                    "/queue/messages",
                    messageDTO);
            System.out.println("✅ WebSocket message sent to SENDER: " + senderId);
            System.out.println("  Actual destination: /user/" + senderId + "/queue/messages");
        } catch (Exception e) {
            System.err.println("❌ Failed to send WebSocket message to sender: " + e.getMessage());
            e.printStackTrace();
        }

        return savedMessage;
    }

    public List<Message> getConversation(Long user1Id, Long user2Id) {
        User user1 = userRepository.findById(user1Id)
                .orElseThrow(() -> new IllegalArgumentException("User1 not found"));
        User user2 = userRepository.findById(user2Id)
                .orElseThrow(() -> new IllegalArgumentException("User2 not found"));

        return messageRepository.findConversation(user1, user2);
    }

    public List<Message> getUserConversations(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return messageRepository.findLatestMessagesForUser(user);
    }

    @Transactional
    public void markMessagesAsRead(Long currentUserId, Long otherUserId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new IllegalArgumentException("Current user not found"));
        User otherUser = userRepository.findById(otherUserId)
                .orElseThrow(() -> new IllegalArgumentException("Other user not found"));

        List<Message> unreadMessages = messageRepository.findConversation(currentUser, otherUser)
                .stream()
                .filter(message -> message.getReceiver().getId().equals(currentUserId) && !message.isRead())
                .collect(Collectors.toList());

        unreadMessages.forEach(message -> message.setRead(true));
        messageRepository.saveAll(unreadMessages);
    }

    public long getUnreadMessageCount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return messageRepository.countUnreadMessages(user);
    }

    public List<User> getConversationPartners(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        List<Message> userMessages = messageRepository.findByUser(user);

        return userMessages.stream()
                .map(message -> message.getOtherUser(userId))
                .distinct()
                .collect(Collectors.toList());
    }

    public MessageDTO convertToMessageDTO(Message message) {
        // Get display names safely - fallback to email if fullName is null
        String senderName = getUserDisplayName(message.getSender());
        String receiverName = getUserDisplayName(message.getReceiver());

        System.out.println("Converting message to DTO:");
        System.out.println("  Sender: " + senderName + " (ID: " + message.getSender().getId() + ")");
        System.out.println("  Receiver: " + receiverName + " (ID: " + message.getReceiver().getId() + ")");

        return MessageDTO.builder()
                .id(message.getId())
                .content(message.getContent())
                .senderId(message.getSender().getId())
                .senderName(senderName)
                .receiverId(message.getReceiver().getId())
                .receiverName(receiverName)
                .timestamp(message.getTimestamp())
                .read(message.isRead())
                .build();
    }

    private String getUserDisplayName(User user) {
        // Try multiple methods to get a display name
        if (user.getFullName() != null && !user.getFullName().trim().isEmpty()) {
            return user.getFullName();
        }
        if (user.getEmail() != null) {
            return user.getEmail().split("@")[0]; // Use email username part
        }
        return "User#" + user.getId();
    }

    // Find messages by sender
    public List<Message> getMessagesBySender(Long senderId) {
        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new IllegalArgumentException("Sender not found"));
        return messageRepository.findBySenderOrderByTimestampDesc(sender);
    }

    // Find messages by receiver
    public List<Message> getMessagesByReceiver(Long receiverId) {
        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new IllegalArgumentException("Receiver not found"));
        return messageRepository.findByReceiverOrderByTimestampDesc(receiver);
    }

    // Get conversation with pagination
    public List<Message> getConversationWithPagination(Long user1Id, Long user2Id) {
        User user1 = userRepository.findById(user1Id)
                .orElseThrow(() -> new IllegalArgumentException("User1 not found"));
        User user2 = userRepository.findById(user2Id)
                .orElseThrow(() -> new IllegalArgumentException("User2 not found"));
        return messageRepository.findConversationWithPagination(user1, user2);
    }

    // Get unread messages for a user
    public List<Message> getUnreadMessages(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return messageRepository.findUnreadMessages(user);
    }

    // Mark a single message as read
    @Transactional
    public void markMessageAsRead(Long messageId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found"));
        message.setRead(true);
        messageRepository.save(message);
    }

    // Debug method to test WebSocket connection
    public void sendTestMessage(Long userId, String testMessage) {
        MessageDTO testDTO = MessageDTO.builder()
                .id(999L)
                .content("TEST: " + testMessage)
                .senderId(0L)
                .senderName("System")
                .receiverId(userId)
                .receiverName("Test User")
                .timestamp(LocalDateTime.now())
                .read(false)
                .build();

        try {
            messagingTemplate.convertAndSendToUser(
                    userId.toString(),
                    "/queue/messages",
                    testDTO);
            System.out.println("✅ Test message sent to user: " + userId);
        } catch (Exception e) {
            System.err.println("❌ Failed to send test message: " + e.getMessage());
        }
    }

    // DTO for WebSocket messages
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MessageDTO {
        private Long id;
        private String content;
        private Long senderId;
        private String senderName;
        private Long receiverId;
        private String receiverName;
        private LocalDateTime timestamp;
        private boolean read;

        @Override
        public String toString() {
            return "MessageDTO{" +
                    "id=" + id +
                    ", content='" + content + '\'' +
                    ", senderId=" + senderId +
                    ", senderName='" + senderName + '\'' +
                    ", receiverId=" + receiverId +
                    ", receiverName='" + receiverName + '\'' +
                    ", timestamp=" + timestamp +
                    ", read=" + read +
                    '}';
        }
    }
}