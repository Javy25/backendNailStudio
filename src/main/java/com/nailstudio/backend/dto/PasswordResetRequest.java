package com.nailstudio.backend.dto;

public record PasswordResetRequest(String token, String password) {
}
