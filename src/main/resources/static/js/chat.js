// chat.js - Complete Real-time WebSocket Chat - FIXED VERSION
class ChatApp {
    constructor() {
        this.stompClient = null;
        this.currentUserId = null;
        this.currentChatReceiverId = null;
        this.isConnected = false;
        this.reconnectAttempts = 0;
        this.maxReconnectAttempts = 5;
        
        console.log('💡 chat.js loaded - ChatApp class initialized');
    }

    // Use connect method to match your HTML
    connect(userId) {
        this.currentUserId = userId;
        console.log('🚀 Initializing chat for user:', this.currentUserId);
        
        // IMPORTANT: Set currentChatReceiverId from the hidden field
        const chatUserIdElement = document.getElementById('currentChatUserId');
        if (chatUserIdElement) {
            this.currentChatReceiverId = chatUserIdElement.value;
            console.log('📍 Set current chat receiver ID:', this.currentChatReceiverId);
        } else {
            console.warn('⚠️ No currentChatUserId element found');
        }
        
        this.connectWebSocket();
        this.setupEventListeners();
    }

    connectWebSocket() {
        try {
            const socket = new SockJS('/ws');
            this.stompClient = Stomp.over(socket);
            
            // Disable debug logs for production
            this.stompClient.debug = null;
            
            this.stompClient.connect({}, (frame) => {
                console.log('✅ WebSocket Connected:', frame);
                this.isConnected = true;
                this.reconnectAttempts = 0;
                
                this.subscribeToMessages();
                this.updateConnectionStatus(true);
                
            }, (error) => {
                console.error('❌ WebSocket connection error:', error);
                this.isConnected = false;
                this.handleReconnection();
            });
            
        } catch (error) {
            console.error('❌ WebSocket initialization error:', error);
            this.handleReconnection();
        }
    }

    subscribeToMessages() {
        if (!this.stompClient || !this.isConnected) {
            console.error('❌ Cannot subscribe - WebSocket not connected');
            return;
        }

        // FIXED: Subscribe to /user/queue/messages (Spring resolves /user automatically)
        const subscriptionPath = '/user/queue/messages';
        console.log('📡 ========================================');
        console.log('📡 SUBSCRIBING TO WEBSOCKET');
        console.log('📡 Subscription path:', subscriptionPath);
        console.log('📡 Current user ID:', this.currentUserId);
        console.log('📡 Current chat receiver ID:', this.currentChatReceiverId);
        console.log('📡 ========================================');

        const subscription = this.stompClient.subscribe(subscriptionPath, (message) => {
            console.log('📨 ========================================');
            console.log('📨 RAW MESSAGE RECEIVED!!!');
            console.log('📨 Subscription path:', subscriptionPath);
            console.log('📨 Message body:', message.body);
            console.log('📨 Message headers:', message.headers);
            console.log('📨 ========================================');
            this.handleIncomingMessage(message);
        });

        console.log('✅ Successfully subscribed to:', subscriptionPath);
        console.log('✅ Subscription ID:', subscription.id);
    }

    handleIncomingMessage(message) {
        console.log('📨 Processing incoming message...');
        
        let messageData;
        try {
            messageData = JSON.parse(message.body);
            console.log('📨 Parsed message data:', messageData);
        } catch (e) {
            console.error('❌ Error parsing message:', e);
            return;
        }

        console.log('📨 Message routing check:', {
            senderId: messageData.senderId,
            receiverId: messageData.receiverId,
            currentUserId: this.currentUserId,
            currentReceiverId: this.currentChatReceiverId
        });

        // FIXED: Handle message based on type and routing
        if (messageData.type === 'TEST') {
            this.handleTestMessage(messageData);
            return;
        }

        // Check if this message belongs to the current chat
        // Message belongs to current chat if:
        // 1. I sent it to the person I'm chatting with, OR
        // 2. The person I'm chatting with sent it to me
        const isSentByMe = messageData.senderId == this.currentUserId;
        const isSentToMe = messageData.receiverId == this.currentUserId;
        const isFromCurrentChat = messageData.senderId == this.currentChatReceiverId;
        const isToCurrentChat = messageData.receiverId == this.currentChatReceiverId;
        
        const belongsToCurrentChat = (isSentByMe && isToCurrentChat) || (isSentToMe && isFromCurrentChat);
        
        console.log('📨 Chat routing decision:', {
            isSentByMe,
            isSentToMe,
            isFromCurrentChat,
            isToCurrentChat,
            belongsToCurrentChat
        });

        if (belongsToCurrentChat) {
            // Message for current chat - add to UI
            const messageType = isSentByMe ? 'sent' : 'received';
            this.addMessageToUI(messageData, messageType);
            
            if (messageType === 'received') {
                this.playNotificationSound();
            }
            this.updateUnreadCount();
        } else if (isSentToMe) {
            // Message from different chat - show notification only
            this.showNewMessageNotification(messageData);
        }
    }

    handleTestMessage(messageData) {
        console.log('🧪 Test message received:', messageData);
        
        // Update UI to show test message
        const testElement = document.createElement('div');
        testElement.className = 'system-message';
        testElement.innerHTML = `
            <div class="test-message">
                <strong>Test Message:</strong> ${messageData.content}
                <br><small>From: ${messageData.senderName} (${messageData.senderId})</small>
            </div>
        `;
        
        const chatMessages = document.getElementById('chatMessages');
        if (chatMessages) {
            chatMessages.appendChild(testElement);
            this.scrollToBottom();
        }
    }

    addMessageToUI(messageData, type) {
        console.log('🎨 Adding message to UI:', { type, content: messageData.content });
        
        const chatMessages = document.getElementById('chatMessages');
        if (!chatMessages) {
            console.error('❌ Chat messages container not found');
            return;
        }

        // Remove empty chat message if exists
        const emptyChat = chatMessages.querySelector('.empty-chat');
        if (emptyChat) {
            emptyChat.remove();
        }

        const messageElement = this.createMessageElement(messageData, type);
        chatMessages.appendChild(messageElement);
        
        this.scrollToBottom();
        this.highlightNewMessage(messageElement);
        
        console.log('✅ Message added to UI successfully');
    }

    createMessageElement(messageData, type) {
        const messageDiv = document.createElement('div');
        const isOwnMessage = type === 'sent' || Number(messageData.senderId) === Number(this.currentUserId);
        
        messageDiv.className = `message ${isOwnMessage ? 'own-message' : 'other-message'}`;
        messageDiv.setAttribute('data-message-id', messageData.id || 'temp-' + Date.now());
        
        const timestamp = messageData.timestamp ? 
            new Date(messageData.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) :
            new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

        const senderNameHtml = !isOwnMessage ? 
            `<div class="message-sender">${this.escapeHtml(messageData.senderName)}</div>` : '';

        messageDiv.innerHTML = `
            ${senderNameHtml}
            <div class="message-content">${this.escapeHtml(messageData.content)}</div>
            <div class="message-time">${timestamp}</div>
        `;

        return messageDiv;
    }

    // FIXED: Correct parameter order - receiverId FIRST, then content
    sendMessage(receiverId, content) {
        if (!this.stompClient || !this.isConnected) {
            console.error('❌ WebSocket not connected - cannot send message');
            this.showConnectionError();
            return false;
        }

        if (!content || !content.trim()) {
            console.error('❌ Empty message content');
            return false;
        }

        // Ensure receiverId is a number
        const numericReceiverId = parseInt(receiverId);
        if (isNaN(numericReceiverId)) {
            console.error('❌ Invalid receiver ID:', receiverId);
            return false;
        }

        const message = {
            senderId: parseInt(this.currentUserId),
            receiverId: numericReceiverId,
            content: content.trim(),
            timestamp: new Date().toISOString(),
            type: 'CHAT'
        };

        console.log('📤 Sending message:', message);

        try {
            // Send via WebSocket
            this.stompClient.send("/app/chat.send", {}, JSON.stringify(message));
            
            console.log('✅ Message sent successfully');
            return true;
            
        } catch (error) {
            console.error('❌ Error sending message:', error);
            this.showMessageError('Failed to send message');
            return false;
        }
    }

    // UI Helper Methods
    scrollToBottom() {
        const chatMessages = document.getElementById('chatMessages');
        if (chatMessages) {
            setTimeout(() => {
                chatMessages.scrollTop = chatMessages.scrollHeight;
            }, 100);
        }
    }

    highlightNewMessage(element) {
        element.classList.add('new-message');
        setTimeout(() => {
            element.classList.remove('new-message');
        }, 2000);
    }

    clearMessageInput() {
        const messageInput = document.getElementById('messageInput');
        if (messageInput) {
            messageInput.value = '';
            messageInput.style.height = 'auto';
        }
    }

    playNotificationSound() {
        // Simple beep sound for notification
        try {
            const audioContext = new (window.AudioContext || window.webkitAudioContext)();
            const oscillator = audioContext.createOscillator();
            const gainNode = audioContext.createGain();
            
            oscillator.connect(gainNode);
            gainNode.connect(audioContext.destination);
            
            oscillator.frequency.value = 800;
            oscillator.type = 'sine';
            
            gainNode.gain.setValueAtTime(0.3, audioContext.currentTime);
            gainNode.gain.exponentialRampToValueAtTime(0.01, audioContext.currentTime + 0.5);
            
            oscillator.start(audioContext.currentTime);
            oscillator.stop(audioContext.currentTime + 0.5);
            
        } catch (error) {
            console.log('🔕 Audio notification not supported');
        }
    }

    showNewMessageNotification(messageData) {
        console.log('🔔 New message from different chat:', messageData);
        
        // Update chat list badge
        this.updateChatBadge(messageData.senderId);
        
        // Show desktop notification if permitted
        if ('Notification' in window && Notification.permission === 'granted') {
            new Notification(`New message from ${messageData.senderName}`, {
                body: messageData.content.substring(0, 100),
                icon: '/favicon.ico',
                tag: 'chat-message'
            });
        }
        
        // Show in-app notification
        this.showInAppNotification(messageData);
    }

    showInAppNotification(messageData) {
        const notification = document.createElement('div');
        notification.className = 'message-notification';
        notification.innerHTML = `
            <div class="notification-content">
                <strong>${messageData.senderName}</strong>
                <p>${this.escapeHtml(messageData.content.substring(0, 100))}</p>
            </div>
            <button class="notification-close">&times;</button>
        `;
        
        notification.style.cssText = `
            position: fixed;
            top: 100px;
            right: 20px;
            background: white;
            border: 2px solid #333;
            border-radius: 8px;
            padding: 15px;
            box-shadow: 0 4px 12px rgba(0,0,0,0.15);
            z-index: 10000;
            max-width: 300px;
            animation: slideInRight 0.3s ease;
        `;
        
        document.body.appendChild(notification);
        
        // Auto-remove after 5 seconds
        setTimeout(() => {
            if (notification.parentNode) {
                notification.parentNode.removeChild(notification);
            }
        }, 5000);
        
        // Close button
        notification.querySelector('.notification-close').onclick = () => {
            notification.parentNode.removeChild(notification);
        };
        
        // Click to open chat
        notification.onclick = () => {
            this.openChat(messageData.senderId);
            notification.parentNode.removeChild(notification);
        };
    }

    updateChatBadge(senderId) {
        const chatItem = document.querySelector(`[data-user-id="${senderId}"]`);
        if (chatItem) {
            let badge = chatItem.querySelector('.unread-badge');
            if (!badge) {
                badge = document.createElement('span');
                badge.className = 'unread-badge';
                badge.textContent = '1';
                chatItem.appendChild(badge);
            } else {
                badge.textContent = parseInt(badge.textContent) + 1;
            }
        }
    }

    openChat(userId) {
        // Implement your chat opening logic here
        console.log('Opening chat with user:', userId);
        // This would typically load the chat history and set currentChatReceiverId
        this.currentChatReceiverId = userId;
        
        // Remove badge when opening chat
        const chatItem = document.querySelector(`[data-user-id="${userId}"]`);
        if (chatItem) {
            const badge = chatItem.querySelector('.unread-badge');
            if (badge) {
                badge.remove();
            }
        }
    }

    // Utility Methods
    escapeHtml(text) {
        const div = document.createElement('div');
        div.textContent = text;
        return div.innerHTML;
    }

    setupEventListeners() {
        // Window focus/blur for connection management
        window.addEventListener('focus', () => {
            if (!this.isConnected) {
                this.connectWebSocket();
            }
        });

        // Page visibility change
        document.addEventListener('visibilitychange', () => {
            if (!document.hidden && !this.isConnected) {
                this.connectWebSocket();
            }
        });
    }

    // Error Handling
    showConnectionError() {
        const errorDiv = document.createElement('div');
        errorDiv.className = 'connection-error';
        errorDiv.innerHTML = `
            <div class="error-content">
                <strong>Connection Lost</strong>
                <p>Attempting to reconnect...</p>
                <button onclick="window.chatApp.connectWebSocket()">Reconnect Now</button>
            </div>
        `;
        
        errorDiv.style.cssText = `
            position: fixed;
            top: 70px;
            left: 50%;
            transform: translateX(-50%);
            background: #ff4757;
            color: white;
            padding: 10px 20px;
            border-radius: 5px;
            z-index: 10000;
        `;
        
        document.body.appendChild(errorDiv);
        
        setTimeout(() => {
            if (errorDiv.parentNode) {
                errorDiv.parentNode.removeChild(errorDiv);
            }
        }, 5000);
    }

    showMessageError(message) {
        // Simple error toast
        const error = document.createElement('div');
        error.textContent = message;
        error.style.cssText = `
            position: fixed;
            bottom: 20px;
            right: 20px;
            background: #ff4757;
            color: white;
            padding: 10px 20px;
            border-radius: 5px;
            z-index: 10000;
        `;
        
        document.body.appendChild(error);
        
        setTimeout(() => {
            if (error.parentNode) {
                error.parentNode.removeChild(error);
            }
        }, 3000);
    }

    handleReconnection() {
        if (this.reconnectAttempts < this.maxReconnectAttempts) {
            this.reconnectAttempts++;
            const delay = Math.min(1000 * Math.pow(2, this.reconnectAttempts), 30000);
            
            console.log(`🔄 Attempting reconnect in ${delay}ms (attempt ${this.reconnectAttempts})`);
            
            setTimeout(() => {
                this.connectWebSocket();
            }, delay);
        } else {
            console.error('❌ Max reconnection attempts reached');
            this.showConnectionError();
        }
    }

    updateConnectionStatus(isConnected) {
        const statusElement = document.getElementById('connectionStatus');
        if (statusElement) {
            statusElement.textContent = isConnected ? 'Connected' : 'Disconnected';
            statusElement.className = isConnected ? 'status-connected' : 'status-disconnected';
        }
    }

    updateUnreadCount() {
        console.log('📊 Updating unread count...');
        fetch('/messages/api/unread-count')
            .then(response => response.json())
            .then(count => {
                console.log('Unread count:', count);
                this.updateUnreadBadges(count);
            })
            .catch(error => console.error('Error updating unread count:', error));
    }

    updateUnreadBadges(count) {
        const badges = document.querySelectorAll('.message-badge, .unread-badge');
        badges.forEach(badge => {
            if (count > 0) {
                badge.textContent = count;
                badge.style.display = 'inline-flex';
            } else {
                badge.style.display = 'none';
            }
        });
    }

    disconnect() {
        if (this.stompClient) {
            this.stompClient.disconnect();
            this.isConnected = false;
            this.updateConnectionStatus(false);
            console.log('🔌 WebSocket disconnected');
        }
    }

    // Test method for debugging
    testWebSocket() {
        console.log('🧪 Testing WebSocket connection...');
        
        if (!this.stompClient || !this.isConnected) {
            console.error('❌ WebSocket not connected for test');
            return;
        }

        const receiverId = this.currentChatReceiverId || document.getElementById('currentChatUserId')?.value;
        if (!receiverId) {
            console.error('❌ No receiver ID available for test');
            return;
        }

        const testMessage = {
            senderId: parseInt(this.currentUserId),
            receiverId: parseInt(receiverId),
            content: 'WebSocket test message - ' + new Date().toLocaleTimeString(),
            timestamp: new Date().toISOString(),
            type: 'TEST'
        };

        console.log('🧪 Sending test message:', testMessage);
        this.stompClient.send("/app/chat.send", {}, JSON.stringify(testMessage));
    }

    // Test receive message method
    testReceiveMessage() {
        console.log('🧪 Testing message reception...');
        
        // Simulate receiving a message
        const testMessage = {
            id: 'test-' + Date.now(),
            content: 'This is a test received message at ' + new Date().toLocaleTimeString(),
            senderId: this.currentChatReceiverId || 19,
            senderName: 'Test User',
            receiverId: this.currentUserId,
            timestamp: new Date().toISOString(),
            type: 'TEST'
        };
        
        console.log('🧪 Simulating received message:', testMessage);
        this.handleIncomingMessage({ body: JSON.stringify(testMessage) });
    }
}

// Initialize global chat app
window.chatApp = new ChatApp();
console.log('💡 chat.js loaded - window.chatApp available:', !!window.chatApp);