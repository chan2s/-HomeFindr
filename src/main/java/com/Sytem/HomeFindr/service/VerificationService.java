package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.entity.VerificationToken;
import com.Sytem.HomeFindr.repository.VerificationTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class VerificationService {

    @Autowired
    private VerificationTokenRepository tokenRepository;

    @Autowired
    private UserService userService;

    public VerificationToken createVerificationToken(User user) {
        VerificationToken token = new VerificationToken();
        token.setToken(UUID.randomUUID().toString());
        token.setUser(user);
        token.setExpiryDate(LocalDateTime.now().plusHours(24));
        return tokenRepository.save(token);
    }

    public boolean verifyToken(String tokenString) {
        Optional<VerificationToken> optionalToken = tokenRepository.findByToken(tokenString);
        if (optionalToken.isEmpty())
            return false;

        VerificationToken token = optionalToken.get();
        if (token.getExpiryDate().isBefore(LocalDateTime.now())) {
            tokenRepository.delete(token);
            return false;
        }

        User user = token.getUser();
        userService.enableUser(user);
        tokenRepository.delete(token);
        return true;
    }
}
