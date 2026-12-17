# Venues and staff requests

Apply `db/2026-12-17_venues_staff_requests.sql` before deploying this backend when schema validation is enabled. The migration adds venues, assignment venue references, and staff requests. It is repeatable and has been checked against disposable PostgreSQL. It has not been applied to any live database.

- `GET /api/venue/all`: tenant venues; authenticated staff and admins.
- `POST /api/venue/`, `PUT /api/venue/{id}`: admin venue creation/editing. Use `active: false` to retire a venue while retaining assignment history.
- Assignment DTOs accept `venueId` and return `venueName`. Venue selection uses the venue address. Foreign-tenant and newly selected inactive venues are rejected.
- `GET /api/staff-request/`: own requests for staff; tenant requests for admins.
- `POST /api/staff-request/`: type (`SHIFT_CHANGE`, `SICK`, `TIME_OFF`), optional assignment ID, start/end local datetimes, optional message. Shift changes require an assignment owned by or delegated to the caller. Caller identity and tenant always come from authentication.
- `PUT /api/staff-request/{id}`: admin review with `status` (`APPROVED` or `REJECTED`) and `version`. Decisions are final; stale or duplicate reviews return 409. This records the decision without automatically changing assignments.

The staff assignment list now includes directly assigned work even if the user has no primary category and marks personally assigned work with `assignedToCurrentUser`.

Verification used `PlanningApiIntegrationTest`, `QualificationApiIntegrationTest`, `AssignmentDelegationApiIntegrationTest`, `AssignmentResponsibleApiIntegrationTest`, `AssignmentApiIntegrationTest`, `AssignmentMapperTest`, and `AssignmentServiceIntegrationTest` (94 passing tests). Tests use disposable PostgreSQL and local HTTP, without calling e-conomic or other live services.
