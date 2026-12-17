package com.tcgstore.crypto;

import static org.junit.jupiter.api.Assertions.*;

import com.tcgstore.TestProps;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmConverterTest {
    private final AesGcmConverter converter = new AesGcmConverter(TestProps.props());

    @Test void roundTrips() {
        assertEquals("123 Main St, Highland", converter.convertToEntityAttribute(converter.convertToDatabaseColumn("123 Main St, Highland")));
    }

    @Test void sameInputGivesDifferentCiphertextEachTime() {
        assertNotEquals(converter.convertToDatabaseColumn("Jane Doe"), converter.convertToDatabaseColumn("Jane Doe"));
    }

    @Test void storedValueDoesNotContainThePlaintext() {
        String stored = converter.convertToDatabaseColumn("SecretStreetName");
        assertFalse(stored.contains("SecretStreetName"));
        assertFalse(new String(Base64.getDecoder().decode(stored), StandardCharsets.ISO_8859_1).contains("SecretStreetName"));
    }

    @Test void tamperedCiphertextIsRejected() {
        byte[] raw = Base64.getDecoder().decode(converter.convertToDatabaseColumn("46322"));
        raw[raw.length - 1] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(raw);
        assertThrows(IllegalStateException.class, () -> converter.convertToEntityAttribute(tampered));
    }

    @Test void nullsPassThrough() {
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(null));
    }

    @Test void refusesToStartWithoutAValidKey() {
        assertThrows(IllegalStateException.class, () -> new AesGcmConverter(TestProps.withEncryptionKey("")));
        assertThrows(IllegalStateException.class, () -> new AesGcmConverter(TestProps.withEncryptionKey(Base64.getEncoder().encodeToString(new byte[16]))));
    }
}
