package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.AlertEntity;
import com.surakshax.backend.model.enums.NotificationStatus;

public interface CaregiverNotificationService {
    NotificationStatus notifyCaregiver(AlertEntity alert);
}
