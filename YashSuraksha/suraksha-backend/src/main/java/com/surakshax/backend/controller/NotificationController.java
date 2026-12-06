package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.NotificationStatusDto;
import com.surakshax.backend.repository.NotificationLogRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationLogRepository notificationLogRepository;

    public NotificationController(NotificationLogRepository notificationLogRepository) {
        this.notificationLogRepository = notificationLogRepository;
    }

    @GetMapping("/latest")
    public ResponseEntity<NotificationStatusDto> latest() {
        return ResponseEntity.ok(notificationLogRepository.findTopByOrderByCreatedAtDesc()
                .map(NotificationStatusDto::from)
                .orElse(null));
    }
}
