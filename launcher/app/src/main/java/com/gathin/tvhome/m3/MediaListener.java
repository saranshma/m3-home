package com.gathin.tvhome.m3;

import android.service.notification.NotificationListenerService;

/**
 * Notification access for Now Playing. Android hands the active media sessions (MediaSessionManager) only to an
 * app with an enabled notification listener, so this service exists to be that listener. It reads nothing: no
 * notification callbacks are overridden.
 */
public final class MediaListener extends NotificationListenerService {
}
