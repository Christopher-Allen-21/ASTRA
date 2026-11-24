package com.astra.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuthResponse {
    private String token;
    private String username;
    private String activeSessionId;
    private String mode;
    private boolean guest;
}
