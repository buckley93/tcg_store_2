package com.tcgstore.dto;

import com.tcgstore.model.Role;

public final class UserDto {
    private UserDto() {}
    public record Profile(Long id, String email, String firstName, String lastName, Role role, boolean emailVerified) {}
}
