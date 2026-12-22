package com.doghood.identity.api.dto;

public record RegisterResponse(String email, boolean verificationSent) {
}
