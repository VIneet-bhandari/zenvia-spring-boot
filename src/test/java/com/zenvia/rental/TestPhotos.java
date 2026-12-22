package com.zenvia.rental;

import org.springframework.mock.web.MockMultipartFile;
import java.util.Base64;

class TestPhotos {
    static MockMultipartFile png() {
        byte[] pixels = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        return new MockMultipartFile("photos", "test.png", "image/png", pixels);
    }
}
