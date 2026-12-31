package com.urs.spellit.member.model.dto;


import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;



@Getter
@NoArgsConstructor
@AllArgsConstructor
public class UserPasswordUpdateRequestDto{

    private String originPassword;
    private String password;
    private String passwordConfirm;
}
