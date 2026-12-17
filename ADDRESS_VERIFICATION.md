# Danish address verification

Supavisor uses Klimadatastyrelsen's Adressevælger, the official replacement for DAWA:
https://confluence.kds.dk/spaces/ADV/overview

Authenticated staff can use `GET /api/address/search?q=...` and `GET /api/address/{id}`. Search returns `{id, label, selectable}`; only full addresses are selectable. Lookup checks that the address and house number are current, and returns the canonical label. Search is bounded to 73 characters and registry calls to four seconds. The documented public token is used by default; `SUPAVISOR_ADDRESS_TOKEN` may override it.

Venue and assignment DTOs now support `addressId`. A supplied new or changed ID is checked server-side; typed text is replaced by the canonical registry label. Unchanged verified address snapshots are retained without a network dependency during unrelated edits and calendar moves. Venue assignments inherit the selected venue's address and ID.

For compatibility, API callers may still store free text without an address ID; that text is explicitly unverified. The UI requires selection for new/changed nonempty addresses and preserves unchanged legacy addresses. No existing records are automatically submitted to the registry or marked verified. e-conomic customer forms and integrations are unchanged.

Apply `db/2026-12-17_verified_addresses.sql` before deploying this backend. The migration only adds nullable address ID columns and preserves existing text.

Tests use an isolated HTTP registry fixture and disposable PostgreSQL. `AddressRegistryTest` covers invalid/stale IDs, concrete address selection, canonical text, outages, search length and legacy snapshots. `PlanningApiIntegrationTest` checks persistence and inheritance. The frontend browser test covers required selection, edits invalidating verification, outages, empty results and stale search responses.
