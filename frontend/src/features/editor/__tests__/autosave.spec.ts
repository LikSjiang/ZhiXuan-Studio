import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AutosaveScheduler } from '../autosave'

describe('AutosaveScheduler', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('停止输入 1 秒后保存', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const scheduler = new AutosaveScheduler(save, { idleMs: 1_000, maxWaitMs: 30_000 })
    scheduler.markDirty()

    await vi.advanceTimersByTimeAsync(999)
    expect(save).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1)
    expect(save).toHaveBeenCalledWith('autosave')
    expect(scheduler.hasPendingChanges).toBe(false)
    scheduler.dispose()
  })

  it('连续输入最长 30 秒强制保存一次', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const scheduler = new AutosaveScheduler(save, { idleMs: 1_000, maxWaitMs: 30_000 })

    for (let elapsed = 0; elapsed < 30_000; elapsed += 500) {
      scheduler.markDirty()
      await vi.advanceTimersByTimeAsync(500)
    }

    expect(save).toHaveBeenCalledTimes(1)
    expect(save).toHaveBeenCalledWith('autosave')
    scheduler.dispose()
  })

  it('显式保存使用调用方原因并取消自动保存定时器', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const scheduler = new AutosaveScheduler(save, { idleMs: 1_000, maxWaitMs: 30_000 })
    scheduler.markDirty()

    await scheduler.flush('manual')
    expect(save).toHaveBeenCalledWith('manual')
    await vi.advanceTimersByTimeAsync(30_000)
    expect(save).toHaveBeenCalledTimes(1)
    scheduler.dispose()
  })

  it('保存失败后保留脏状态并允许再次重试', async () => {
    const save = vi
      .fn()
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValue(undefined)
    const scheduler = new AutosaveScheduler(save, { idleMs: 1_000, maxWaitMs: 30_000 })
    scheduler.markDirty()

    await vi.advanceTimersByTimeAsync(1_000)
    expect(scheduler.hasPendingChanges).toBe(true)
    await vi.advanceTimersByTimeAsync(1_000)
    expect(save).toHaveBeenCalledTimes(2)
    expect(scheduler.hasPendingChanges).toBe(false)
    scheduler.dispose()
  })

  it('销毁后不再触发保存', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const scheduler = new AutosaveScheduler(save, { idleMs: 1_000, maxWaitMs: 30_000 })
    scheduler.markDirty()
    scheduler.dispose()

    await vi.advanceTimersByTimeAsync(30_000)
    expect(save).not.toHaveBeenCalled()
  })
})
