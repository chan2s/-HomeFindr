package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Message;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.MessageService;
import com.Sytem.HomeFindr.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/messages")
public class MessageController {

    @Autowired
    private MessageService messageService;

    @Autowired
    private UserService userService;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/chat.send")
    public void sendMessage(@Payload Map<String, Object> messagePayload, SimpMessageHeaderAccessor headerAccessor) {
        try {
            System.out.println("🎯 WebSocket message received in controller!");
            System.out.println("Raw payload: " + messagePayload);

            // Extract values with proper type handling
            Long senderId = extractLongValue(messagePayload.get("senderId"));
            Long receiverId = extractLongValue(messagePayload.get("receiverId"));
            String content = (String) messagePayload.get("content");

            System.out.println("📨 Parsed WebSocket message:");
            System.out.println("  Sender ID: " + senderId);
            System.out.println("  Receiver ID: " + receiverId);
            System.out.println("  Content: " + content);

            if (content != null && !content.trim().isEmpty() && senderId != null && receiverId != null) {
                Message sentMessage = messageService.sendMessage(senderId, receiverId, content.trim());
                System.out.println("✅ Message processed and saved: " + sentMessage.getId());

                // Send confirmation via WebSocket
                sendWebSocketMessage(sentMessage);
            } else {
                System.err.println("❌ Invalid message payload: " + messagePayload);
            }
        } catch (Exception e) {
            System.err.println("❌ Error processing WebSocket message: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private Long extractLongValue(Object value) {
        if (value == null)
            return null;
        if (value instanceof Long)
            return (Long) value;
        if (value instanceof Integer)
            return ((Integer) value).longValue();
        if (value instanceof String) {
            try {
                return Long.valueOf((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    // Update ONLY the sendWebSocketMessage method in your MessageController.java

    private void sendWebSocketMessage(Message message) {
        try {
            // Convert to DTO
            MessageService.MessageDTO messageDTO = messageService.convertToMessageDTO(message);

            // FIXED: Use email (username) instead of ID for Spring Security Principal
            String receiverUsername = message.getReceiver().getEmail();
            String senderUsername = message.getSender().getEmail();

            System.out.println("? Sending WebSocket message:");
            System.out.println("  Message DTO: " + messageDTO);
            System.out.println("  From: " + senderUsername + " (ID: " + message.getSender().getId() + ")");
            System.out.println("  To: " + receiverUsername + " (ID: " + message.getReceiver().getId() + ")");
            System.out.println("  Content: " + messageDTO.getContent());

            // Send to receiver using their EMAIL as principal
            messagingTemplate.convertAndSendToUser(
                    receiverUsername, // FIXED: Use email, not ID
                    "/queue/messages",
                    messageDTO);
            System.out.println("? WebSocket message sent to RECEIVER: " + message.getReceiver().getId());
            System.out.println("  Actual destination: /user/" + receiverUsername + "/queue/messages");

            // Send to sender (for their own UI update) using their EMAIL
            messagingTemplate.convertAndSendToUser(
                    senderUsername, // FIXED: Use email, not ID
                    "/queue/messages",
                    messageDTO);
            System.out.println("? WebSocket message sent to SENDER: " + message.getSender().getId());
            System.out.println("  Actual destination: /user/" + senderUsername + "/queue/messages");

        } catch (Exception e) {
            System.err.println("❌ Error sending WebSocket message: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @MessageMapping("/chat.test.receive")
    public void testReceiveMessage(@Payload Map<String, Object> testPayload) {
        try {
            Long userId = Long.valueOf(testPayload.get("userId").toString());
            String testMessage = (String) testPayload.get("message");

            // Create a test message DTO
            MessageService.MessageDTO testDTO = MessageService.MessageDTO.builder()
                    .id(999L)
                    .content("TEST RECEIVE: " + testMessage)
                    .senderId(1L) // Different user
                    .senderName("Test User")
                    .receiverId(userId)
                    .receiverName("You")
                    .timestamp(LocalDateTime.now())
                    .read(false)
                    .build();

            // Send test message to the user
            messagingTemplate.convertAndSendToUser(
                    userId.toString(),
                    "/queue/messages",
                    testDTO);

            System.out.println("✅ Test RECEIVE message sent to user: " + userId);
        } catch (Exception e) {
            System.err.println("❌ Test RECEIVE WebSocket failed: " + e.getMessage());
        }
    }

    // Messaging Dashboard
    @GetMapping
    public String messagesDashboard(Authentication authentication, Model model) {
        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            List<User> allUsers = userService.findAllUsers();
            List<Message> recentConversations = messageService.getUserConversations(currentUser.getId());
            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

            model.addAttribute("currentUser", currentUser);
            model.addAttribute("allUsers", allUsers);
            model.addAttribute("recentConversations", recentConversations);
            model.addAttribute("unreadCount", unreadCount);

            return "messages/dashboard";

        } catch (Exception e) {
            model.addAttribute("error", "Error loading messages: " + e.getMessage());
            return "messages/dashboard";
        }
    }

    // Chat with specific user
    @GetMapping("/chat/{userId}")
    public String chatWithUser(@PathVariable Long userId, Authentication authentication, Model model) {
        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            User otherUser = userService.findById(userId);
            if (otherUser == null) {
                throw new IllegalArgumentException("User not found with ID: " + userId);
            }

            List<Message> conversation = messageService.getConversation(currentUser.getId(), userId);
            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());
            List<User> allUsers = userService.findAllUsers();

            // Mark messages as read when opening chat
            messageService.markMessagesAsRead(currentUser.getId(), userId);

            // CRITICAL: Add both currentUser and currentChatUser
            model.addAttribute("currentUser", currentUser);
            model.addAttribute("currentChatUser", otherUser);
            model.addAttribute("otherUser", otherUser);
            model.addAttribute("conversation", conversation);
            model.addAttribute("allUsers", allUsers);
            model.addAttribute("unreadCount", unreadCount);

            System.out.println("? Loading chat between " + currentUser.getId() + " and " + otherUser.getId());

            return "messages/chat";

        } catch (Exception e) {
            model.addAttribute("error", "Error loading chat: " + e.getMessage());
            return "redirect:/messages";
        }
    }

    // API to send message
    @PostMapping("/send")
    @ResponseBody
    public ResponseEntity<?> sendMessageApi(@RequestParam Long receiverId,
            @RequestParam String content,
            Authentication authentication) {
        try {
            String email = authentication.getName();
            User sender = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            System.out.println("? API - Sending message from " + sender.getId() + " to " + receiverId + ": " + content);

            Message message = messageService.sendMessage(sender.getId(), receiverId, content);

            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Message sent successfully");
            response.put("messageId", message.getId());
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            System.err.println("Error sending message: " + e.getMessage());
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("error", e.getMessage());
            return ResponseEntity.badRequest().body(response);
        }
    }

    // Get conversation API
    @GetMapping("/api/conversation/{userId}")
    @ResponseBody
    public ResponseEntity<?> getConversation(@PathVariable Long userId, Authentication authentication) {
        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            List<Message> conversation = messageService.getConversation(currentUser.getId(), userId);
            return ResponseEntity.ok(conversation);

        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error: " + e.getMessage());
        }
    }

    // Get unread count API
    @GetMapping("/api/unread-count")
    @ResponseBody
    public ResponseEntity<?> getUnreadCount(Authentication authentication) {
        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());
            return ResponseEntity.ok(unreadCount);

        } catch (Exception e) {
            return ResponseEntity.ok(0);
        }
    }

    // Debug endpoint to check WebSocket connections
    @GetMapping("/debug/websocket")
    @ResponseBody
    public String debugWebSocket(Authentication authentication) {
        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            return String.format("""
                    <h3>WebSocket Debug Info</h3>
                    <p><strong>Current User:</strong> %s (ID: %d)</p>
                    <p><strong>WebSocket Endpoint:</strong> /ws</p>
                    <p><strong>Send Destination:</strong> /app/chat.send</p>
                    <p><strong>Subscribe Destination:</strong> /user/%d/queue/messages</p>
                    <p><strong>Status:</strong> ✅ Active</p>
                    """,
                    currentUser.getEmail(),
                    currentUser.getId(),
                    currentUser.getId());
        } catch (Exception e) {
            return "<p>Error: " + e.getMessage() + "</p>";
        }
    }
}