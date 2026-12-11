package com.zhixuan.studio.api.sync.service;

import com.zhixuan.studio.api.sync.dto.SyncDtos.PushRequest;
import com.zhixuan.studio.api.sync.model.SyncModels.OfflineManifest;
import com.zhixuan.studio.api.sync.model.SyncModels.PullResponse;
import com.zhixuan.studio.api.sync.model.SyncModels.PushReceipt;

import java.util.UUID;

public interface SyncService {

    PullResponse pull(UUID workspaceId, UUID deviceId, UUID bookId, String cursor, int limit);

    PushReceipt push(UUID workspaceId, UUID deviceId, UUID bookId, PushRequest request);

    OfflineManifest manifest(UUID workspaceId, UUID bookId);
}
