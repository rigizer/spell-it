package com.urs.spellit.voice;

import com.urs.spellit.common.util.SecurityUtil;
import com.urs.spellit.websocket.RoomManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/voice")
@RequiredArgsConstructor
public class VoiceController {
    private final TurnCredentialService turnCredentialService;
    private final RoomManager roomManager;

    /** 음성 채팅 중계 서버의 임시 계정. 게임 중인 회원에게만 준다 */
    @GetMapping("/credentials")
    public ResponseEntity<Object> getCredentials() {
        if (!turnCredentialService.isEnabled()) {
            return ResponseEntity.ok(Map.of("enabled", false));
        }
        long memberId = SecurityUtil.getCurrentMemberId();
        if (!roomManager.isInRoom(memberId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(turnCredentialService.issue(memberId));
    }
}
