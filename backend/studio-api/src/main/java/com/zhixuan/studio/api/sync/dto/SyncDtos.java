package com.zhixuan.studio.api.sync.dto;

import com.zhixuan.studio.api.sync.model.SyncModels.SyncOperation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class SyncDtos {

    private SyncDtos() {
    }

    public record PushRequest(@NotEmpty @Size(max = 100) List<@Valid SyncOperation> operations) {
    }
}
