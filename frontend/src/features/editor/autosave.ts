export interface AutosaveOptions {
  idleMs?: number
  maxWaitMs?: number
}

export class AutosaveScheduler {
  private readonly idleMs: number
  private readonly maxWaitMs: number
  private idleTimer: ReturnType<typeof setTimeout> | null = null
  private maxTimer: ReturnType<typeof setTimeout> | null = null
  private dirty = false
  private disposed = false
  private inFlight: Promise<void> | null = null

  constructor(
    private readonly save: (reason: string) => Promise<void>,
    options: AutosaveOptions = {},
  ) {
    this.idleMs = options.idleMs ?? 1_000
    this.maxWaitMs = options.maxWaitMs ?? 30_000
  }

  get hasPendingChanges(): boolean {
    return this.dirty
  }

  markDirty(): void {
    if (this.disposed) return
    this.dirty = true
    this.clearIdleTimer()
    this.idleTimer = setTimeout(() => {
      void this.flush('autosave').catch(() => undefined)
    }, this.idleMs)
    if (this.maxTimer === null) {
      this.maxTimer = setTimeout(() => {
        void this.flush('autosave').catch(() => undefined)
      }, this.maxWaitMs)
    }
  }

  async flush(reason: string = 'autosave'): Promise<void> {
    this.clearTimers()
    if (this.inFlight) return this.inFlight
    if (!this.dirty || this.disposed) return
    this.dirty = false
    this.inFlight = this.save(reason)
    try {
      await this.inFlight
    } catch (error) {
      this.dirty = true
      throw error
    } finally {
      this.inFlight = null
      if (this.dirty && !this.disposed) {
        this.idleTimer = setTimeout(() => {
          void this.flush('autosave').catch(() => undefined)
        }, this.idleMs)
      }
    }
    if (reason !== 'autosave') this.clearTimers()
  }

  dispose(): void {
    this.disposed = true
    this.clearTimers()
  }

  private clearIdleTimer(): void {
    if (this.idleTimer !== null) {
      clearTimeout(this.idleTimer)
      this.idleTimer = null
    }
  }

  private clearTimers(): void {
    this.clearIdleTimer()
    if (this.maxTimer !== null) {
      clearTimeout(this.maxTimer)
      this.maxTimer = null
    }
  }
}
