package com.urs.spellit.member.model.dto;

/** 덱을 저장할 때 받는 카드. 카드 내용은 서버의 값을 쓰므로 id 만 받는다 */
public record CardIdDto(Long id) {
}
