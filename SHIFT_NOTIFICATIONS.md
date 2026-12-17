# Shift notifications

Staff receive persistent in-app notifications when a shift's time, location, notes, name, responsible person, cancellation, active status, or resources change. Current delegates and both the previous and new responsible person are notified. Delegation additions and removals also notify the affected employee. Unchanged saves and failed edits do not create notifications.

The employee overview shows unread counts and the latest 100 notifications, with individual and bulk read actions. It refreshes every 30 seconds while visible and on window focus. New notifications refresh the shift list. Read state persists per user; all inbox endpoints are tenant- and user-scoped. Bulk marking uses the latest displayed notification ID so concurrent arrivals remain unread.

Apply `db/2026-12-17_shift_notifications.sql` before deploying. Notification inserts share the shift update transaction. Existing shifts are not backfilled. This implements in-app notifications, not email or device push.

Validation: assignment, delegation, responsible-person, planning API and assignment-service integration suites; mocked browser flow covers unread counts, incoming changes and read persistence after reload. No e-conomic integration is involved.
