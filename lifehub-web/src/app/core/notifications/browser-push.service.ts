import { Injectable, inject, signal } from '@angular/core';
import { SwPush } from '@angular/service-worker';
import { firstValueFrom } from 'rxjs';

import { NotificationApi } from '../api/notification.api';

/**
 * What this browser can do about push right now:
 * - unsupported: no service worker or Push API (for example the dev server, or an old browser)
 * - unavailable: the server has push turned off
 * - blocked: the user denied notifications for LifeHub in the browser
 * - off / on: whether this browser is subscribed
 */
export type PushState = 'loading' | 'unsupported' | 'unavailable' | 'blocked' | 'off' | 'on';

/**
 * Turns browser push on and off for this browser. Angular's service worker owns the subscription and shows the
 * pushed notifications; notification (the service) only needs the subscription to send to.
 */
@Injectable({ providedIn: 'root' })
export class BrowserPush {
  private readonly swPush = inject(SwPush);
  private readonly api = inject(NotificationApi);

  readonly state = signal<PushState>('loading');
  private publicKey: string | null = null;

  /** Works out the state: server config, browser support, permission and the current subscription. */
  async refresh(): Promise<void> {
    const config = await this.api.pushConfig();
    this.publicKey = config.publicKey;
    if (!config.enabled || !config.publicKey) {
      this.state.set('unavailable');
      return;
    }
    if (!this.swPush.isEnabled || typeof Notification === 'undefined') {
      this.state.set('unsupported');
      return;
    }
    if (Notification.permission === 'denied') {
      this.state.set('blocked');
      return;
    }
    const subscription = await firstValueFrom(this.swPush.subscription);
    if (subscription) {
      // Send it again: harmless, and repairs a subscription the server forgot (for example after it expired).
      await this.api.savePushSubscription(subscription.toJSON());
    }
    this.state.set(subscription ? 'on' : 'off');
  }

  /** Asks the browser for permission, subscribes and tells notification. */
  async enable(): Promise<void> {
    if (!this.publicKey) {
      throw new Error('Browser notifications are not set up on this server.');
    }
    try {
      const subscription = await this.swPush.requestSubscription({ serverPublicKey: this.publicKey });
      await this.api.savePushSubscription(subscription.toJSON());
      this.state.set('on');
    } catch (error) {
      if (typeof Notification !== 'undefined' && Notification.permission === 'denied') {
        this.state.set('blocked');
        return;
      }
      throw error;
    }
  }

  /** Forgets this browser on the server, then unsubscribes it. */
  async disable(): Promise<void> {
    const subscription = await firstValueFrom(this.swPush.subscription);
    if (subscription) {
      await this.api.deletePushSubscription(subscription.endpoint);
      await this.swPush.unsubscribe();
    }
    this.state.set('off');
  }
}
