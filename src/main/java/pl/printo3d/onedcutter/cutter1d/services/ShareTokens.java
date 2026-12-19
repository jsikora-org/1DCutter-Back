package pl.printo3d.onedcutter.cutter1d.services;

import java.security.SecureRandom;
import java.util.Base64;

/** Token linku udostępnienia: 24 losowe bajty (192 bity), base64url — nie do zgadnięcia. */
final class ShareTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private ShareTokens() {
    }

    static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
