package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Message;
import com.Sytem.HomeFindr.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {

    // Find conversation between two users
    @Query("SELECT m FROM Message m WHERE (m.sender = :user1 AND m.receiver = :user2) OR (m.sender = :user2 AND m.receiver = :user1) ORDER BY m.timestamp ASC")
    List<Message> findConversation(@Param("user1") User user1, @Param("user2") User user2);

    // Find all messages for a user (both sent and received)
    @Query("SELECT m FROM Message m WHERE m.sender = :user OR m.receiver = :user ORDER BY m.timestamp DESC")
    List<Message> findByUser(@Param("user") User user);

    // Find unread messages for a user
    @Query("SELECT m FROM Message m WHERE m.receiver = :user AND m.isRead = false ORDER BY m.timestamp DESC")
    List<Message> findUnreadMessages(@Param("user") User user);

    // Count unread messages for a user
    @Query("SELECT COUNT(m) FROM Message m WHERE m.receiver = :user AND m.isRead = false")
    long countUnreadMessages(@Param("user") User user);

    // Find latest message for each conversation
    @Query("SELECT m FROM Message m WHERE m.id IN (" +
            "SELECT MAX(m2.id) FROM Message m2 WHERE m2.sender = :user OR m2.receiver = :user GROUP BY " +
            "CASE WHEN m2.sender = :user THEN m2.receiver.id ELSE m2.sender.id END)")
    List<Message> findLatestMessagesForUser(@Param("user") User user);

    // Find messages by sender
    List<Message> findBySenderOrderByTimestampDesc(User sender);

    // Find messages by receiver
    List<Message> findByReceiverOrderByTimestampDesc(User receiver);

    // Find messages between two users with pagination
    @Query("SELECT m FROM Message m WHERE (m.sender = :user1 AND m.receiver = :user2) OR (m.sender = :user2 AND m.receiver = :user1) ORDER BY m.timestamp DESC")
    List<Message> findConversationWithPagination(@Param("user1") User user1, @Param("user2") User user2);
}