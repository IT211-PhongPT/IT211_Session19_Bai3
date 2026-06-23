package com.example.it211_session19_bt3;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = It211Session19Bt3Application.class)
public class RefreshTokenServiceTest {

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    public void testMultipleDevicesAndLogout() {
        User user = new User("phong", "password");
        user = userRepository.save(user);

        RefreshToken phoneToken = refreshTokenService.createRefreshToken(user.getId(), "PHONE_123");
        RefreshToken tabletToken = refreshTokenService.createRefreshToken(user.getId(), "TABLET_456");

        assertNotNull(phoneToken);
        assertNotNull(tabletToken);

        Optional<RefreshToken> foundPhone = refreshTokenRepository.findByToken(phoneToken.getToken());
        Optional<RefreshToken> foundTablet = refreshTokenRepository.findByToken(tabletToken.getToken());

        assertTrue(foundPhone.isPresent());
        assertTrue(foundTablet.isPresent());

        refreshTokenService.revokeToken(user.getId(), "PHONE_123");

        foundPhone = refreshTokenRepository.findByToken(phoneToken.getToken());
        foundTablet = refreshTokenRepository.findByToken(tabletToken.getToken());

        assertFalse(foundPhone.isPresent());
        assertTrue(foundTablet.isPresent());

        refreshTokenService.revokeAllTokens(user.getId());

        foundTablet = refreshTokenRepository.findByToken(tabletToken.getToken());
        assertFalse(foundTablet.isPresent());
    }

    @Test
    public void testCleanupExpiredTokens() {
        User user = new User("phong_expired_test", "password");
        user = userRepository.save(user);

        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setToken("EXPIRED_TOKEN_XYZ");
        token.setExpiryDate(Instant.now().minusSeconds(100));
        token.setDeviceId("PC_789");
        refreshTokenRepository.save(token);

        int cleaned = refreshTokenService.cleanupExpiredTokens();
        assertTrue(cleaned > 0);

        Optional<RefreshToken> found = refreshTokenRepository.findByToken("EXPIRED_TOKEN_XYZ");
        assertFalse(found.isPresent());
    }
}
