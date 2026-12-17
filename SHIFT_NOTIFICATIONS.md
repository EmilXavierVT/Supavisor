# Shift notifications

Staff receive persistent in-app notifications when a shift's time, location, notes, name, responsible person, cancellation, active status, or resources change. Current delegates and both the previous and new responsible person are notified. Delegation additions and removals also notify the affected employee. Unchanged saves and failed edits do not create notifications.

The employee overview shows unread counts and the latest 100 notifications, with individual and bulk read actions. It refreshes every 30 seconds while visible and on window focus. New notifications refresh the shift list. Read state persists per user; all inbox endpoints are tenant- and user-scoped. Bulk marking uses the latest displayed notification ID so concurrent arrivals remain unread.

Apply `db/2026-12-17_shift_notifications.sql` before deploying. Notification inserts share the shift update transaction. Existing shifts are not backfilled. Browser push is also available as described below; email notifications are not sent.

Validation: assignment, delegation, responsible-person, planning API and assignment-service integration suites; mocked browser flow covers unread counts, incoming changes and read persistence after reload. No e-conomic integration is involved.

## Browser push

Staff opt in from Settings > Push notifications > Enable push notifications, separately on each browser/device. Permission is requested only after clicking. iPhone/iPad users must first add Supavisor to the Home Screen and open that installed app. An installable manifest and push-only service worker are included; authenticated pages and API responses are never cached by the worker. Clicking a push opens the assignment and retains that destination through login.

Shift creation with a responsible employee and subsequent responsible-person changes now explicitly notify that employee. Existing relevant shift changes and delegation events use the same flow. One delivery is queued per subscribed device in the same transaction as the notification; old notifications are not backfilled. The worker polls every five seconds, retries transient failures with backoff (up to eight attempts, at most 24 hours), and removes 404/410 expired subscriptions. A notification ID tag collapses duplicate device displays if delivery succeeds just before a worker crash. Successful HTTP delivery means provider acceptance, not proof the device displayed it; browser settings, OS Focus mode, offline state and vendor policies can delay or prevent display.

Apply `db/2026-12-17_web_push.sql` before deploying. Generate VAPID keys once on the deployment host with `java -cp 'classes:dependency/*' app.services.push.GeneratePushKeys /private/path/web-push.env`, then pass that private environment file to the backend. It contains WEB_PUSH_PUBLIC_KEY, WEB_PUSH_PRIVATE_KEY and WEB_PUSH_SUBJECT. Keep the key stable between releases and backed up privately; do not commit it. The public key alone is exposed through the authenticated `/push/config` endpoint. The worker starts only when both keys are present and validates the key pair at startup.

Authenticated subscription writes are scoped to the current tenant and user, with at most 20 devices. Endpoint ownership cannot be transferred between accounts. HTTPS endpoints are restricted to Google, Mozilla, Apple and Windows push hosts; redirects are disabled and outbound requests have bounded timeouts. Subscription capability URLs and encryption keys are never returned by APIs. Production request-body debug logging is disabled. Disabling push or signing out unsubscribes this device; already-displayed OS notifications may remain until dismissed. Permission revocation or subscription expiry can require enabling push again.

Tests cover responsible creation/reassignment, rollback/no-op suppression, multiple devices, tenant/user ownership, unsafe endpoints, retry/expiration cleanup, VAPID signing/encrypted requests, opt-in/readiness/permission denial, service-worker notification display without open windows, and safe notification navigation. Real-device delivery needs an opted-in browser; headless Chrome in this environment refuses creation of a real push subscription.

## Clearing the inbox

The notification dropdown has a Clear notifications button. It dismisses the current user's notifications through the newest displayed ID, including already-read items, so arrivals after that snapshot remain visible. Clearing persists across devices and removes cleared items from unread counts. Records remain internally for delivery references; unsent push jobs skip cleared notifications. Notifications already accepted by a browser push provider cannot be recalled. Apply `db/2026-12-17_clear_notifications.sql` before deploying.
