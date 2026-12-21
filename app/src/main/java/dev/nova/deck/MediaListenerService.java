package dev.nova.deck;

import android.service.notification.NotificationListenerService;

/**
 * Lets the Now playing widget read which media is playing. Android only shares media sessions
 * with apps that have notification access; this service does nothing else with notifications.
 */
public final class MediaListenerService extends NotificationListenerService {}
