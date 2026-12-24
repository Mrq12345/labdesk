package dev.labdesk.service.impl;

import dev.labdesk.mapper.DeviceCacheMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
class DeviceCacheInvalidation {
    private final DeviceCacheMapper cache;

    DeviceCacheInvalidation(DeviceCacheMapper cache) {
        this.cache = cache;
    }

    void afterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.invalidate();
            }
        });
    }
}
