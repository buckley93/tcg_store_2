package com.tcgstore.model;

import com.tcgstore.crypto.AesGcmConverter;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Every personal field is AES-256-GCM encrypted at rest. */
@Entity @Table(name = "addresses") @Getter @Setter @NoArgsConstructor
public class Address {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false, unique = true) private Long userId;
    @Convert(converter = AesGcmConverter.class) private String fullName;
    @Convert(converter = AesGcmConverter.class) private String line1;
    @Convert(converter = AesGcmConverter.class) private String line2;
    @Convert(converter = AesGcmConverter.class) private String city;
    @Convert(converter = AesGcmConverter.class) private String state;
    @Convert(converter = AesGcmConverter.class) private String postalCode;
    @Convert(converter = AesGcmConverter.class) private String country;

    public String asText() {
        return fullName + "\n" + line1 + (line2 == null || line2.isBlank() ? "" : "\n" + line2)
            + "\n" + city + ", " + state + " " + postalCode + "\n" + country;
    }
}
