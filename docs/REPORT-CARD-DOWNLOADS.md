# Direct report-card downloads

The Result Cards page offers Download Card PDF for the selected pupil and
Download Class PDF for the current class. Both use the existing card builder,
published subjects, current term/session and existing result permissions.
The PDF is made locally; report content is not uploaded to another service.

Files and print titles use the class label and term, for example
`Creche First Term Report Card.pdf`. Print Card rebuilds the selected pupil so
a previous class download cannot accidentally make it print the whole class.

Each PDF page contains one card rendered at a fixed width, independently of
phone width. Fonts and images finish loading before rendering. Cards render
one at a time to limit canvas memory. The bundled libraries and their licenses
are in `vendor/` (html2canvas 1.4.1, jsPDF 4.2.1).

Android app 1.3.8 adds NativeFiles PDF saving and uses the page title for print
jobs. Android 10 and later save directly to Downloads using MediaStore; older
Android versions use the system file picker with the filename supplied. Older
school app builds show an update message instead of attempting unsupported
blob downloads. The updated APK uses the existing application ID and signing
certificate, so it installs as an update.

## Validation (2026-12-08)

- Generated a 34-page PDF from a synthetic class through the class-download
  flow. Verified valid A4 pages and filename; no school records were written.
- At a 390px phone viewport, generated a synthetic 15-subject single-card PDF
  and inspected the rendered page, including logo and signature.
- Checked all three term filenames, permission denial, print title and title
  restoration, and removal of temporary rendering elements.
- Built the release APK and verified its signature matches the previous APK.
- Parsed every inline portal script and ran `git diff --check`.
- The existing `tests/result-client-boundary-contract.mjs` fails on a direct
  Supabase boundary in the unchanged baseline as well as this revision.
- Native saving has not been exercised on a physical phone.
