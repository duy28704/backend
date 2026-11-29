package com.example.doan.dto;

import lombok.Data;

@Data
public class RegisterRequest {

    private String username;

    private String email;

    private String password;

    private String fullName;

    private String name;

    private String phone;

    private String turnstileToken;

    private String otp;
}