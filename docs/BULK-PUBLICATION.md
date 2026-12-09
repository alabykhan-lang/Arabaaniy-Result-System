# Publish or unpublish every subject

Score Entry now has Publish All and Unpublish All above the subject list and
the individual score sheet. They apply to all configured subjects in the
selected class, term and academic session, using the existing authenticated
publication endpoint and permissions. Closed contexts disable both buttons.

Publish All stops delayed score saves, awaits active writes and flushes the
current class/term/session's pending marks before publishing. If pending marks
remain, publication stops. It skips subjects already in the requested state.
After either action it reads publication back from the server and replaces the
local publication cache before showing success. Marks are not cleared.

Requests use the existing per-subject API. A failure can leave earlier subjects
changed; the page explicitly reports an incomplete change, refreshes the
badges when possible, and allows a retry. Repeated clicks are disabled while
the operation runs. A class/term/session change stops further requests.

Validation, 2026-12-09:

- `node tests/bulk-publication.mjs`: save ordering, class/term/session scope,
  publish/unpublish readback, closed/signed-out contexts, save and read
  failures, partial change, retry, unpersisted response, context switch and
  duplicate clicks.
- Browser at 390px: clicked both buttons using example data and intercepted
  network calls. All 11 subject badges changed to Published, then all 11 to
  Draft; both buttons fitted the screen.
- Inline portal scripts parse; `git diff --check` passes.
- School records were not changed for testing. The live database publication
  path was not exercised with school results.
