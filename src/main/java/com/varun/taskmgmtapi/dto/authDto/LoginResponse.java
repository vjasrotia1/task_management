package com.varun.taskmgmtapi.dto.authDto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LoginResponse {
private String token;

}

//your existing JWT already contains the user's role claim (ADMIN or USER), along with the user ID and email. We don't need to change your backend login response.