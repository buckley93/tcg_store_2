package com.tcgstore.service;

import com.tcgstore.dto.UserDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.User;
import com.tcgstore.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private final UserRepository users;
    public UserService(UserRepository users) { this.users = users; }

    public User require(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public UserDto.Profile profile(Long id) { return toProfile(require(id)); }

    public static UserDto.Profile toProfile(User u) {
        return new UserDto.Profile(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(), u.getRole(), u.isEmailVerified());
    }
}
