package com.findback.user;

/** The signed-in user's own profile. Email is only ever returned to its owner or to administrators. */
public record UserDto(Long id, String email, String displayName, Role role) {

    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }
}
