# Development progress

## Completed in this implementation pass

- Phase 1: inspected the starter project and defined the layers, request workflow, and Firestore model.
- Phase 2: added Hilt, Firebase Auth/Firestore, Navigation Compose, repository bindings, a Material 3 light/dark theme, and the role-aware navigation shell.
- Phase 3: implemented email/password sign-in, account creation, profile persistence, auth-state observation, and sign-out.
- Phase 4: implemented transaction-safe group creation and join-code validation, membership role models, and owner/member-scoped Firestore rules.
- Phase 5: implemented draft creation, multi-item add/edit/remove, review, submission, owner status updates, owner-requested reopening, request history, and member history.
- Phase 6: implemented live owner/member dashboards, request summaries, recent requests, and owner filters for member, date, and status.
- Phase 7: implemented an XLSX workbook export with item-level rows, requester attribution, column sizing, a frozen header area, filters, and Android document-picker save/share.
- Added an XLSX export unit test.
- Migrated Hilt code generation from KAPT to KSP for AGP 9 compatibility and aligned the Firebase BoM with the Kotlin compiler in this project.
- Built the debug APK successfully and installed it on the connected `A015` device (Android 16) using `:app:installDebug`.
- Ran `:app:testDebugUnitTest` successfully.
- Added Credential Manager Google sign-in to login and registration, enabled the Google provider for Firebase Auth, and registered the local debug SHA-1/SHA-256 fingerprints.
- Rebuilt and installed the Google sign-in build on `A015`; unit tests passed.
- Fixed dashboard role/listener feedback that restarted Firestore observers as the group owner role loaded; debug build, unit tests, and device install succeeded after the fix.
- Added owner-only organisation deactivation from the setup/list screen with confirmation, rules enforcement, and safe retention of Firestore history. Added global IME insets and a scrollable sign-in layout.
- Validated and deployed the deactivation security rules. Debug APK compilation and unit tests passed; install was attempted but no device was connected at that time.

## Pending

- Confirm Email/Password is enabled in Firebase Authentication, then test registration/sign-in against the project.
- Rebuild and install after adding `app/google-services.json` to validate Firebase initialization on device.
- Configure and implement Google Sheets OAuth/API export. It is not available in the app and is not claimed to work.
- Add and run workflow, repository, ViewModel, instrumentation, and Firestore security-rule tests; current unit coverage is limited to XLSX generation.

## Known environment issues

- The app config points to Firebase project `prmaterial` (project number `748699370901`). The Firebase MCP environment and `.firebaserc` now target this project and repository.
- Created the `(default)` Standard Firestore database in `asia-south1`; deployed `firestore.rules` and `firestore.indexes.json` through Firebase MCP.
- Initialized Email/Password provider configuration through Firebase MCP. Confirm in Firebase Console that Email/Password is enabled before testing account creation.
- A separate earlier project `prmaterial-procurement` exists but is not used by this app.
- `app/google-services.json` is present. Rebuild and reinstall to include its Google Services resources.
- `firebase` is not available on this shell's PATH, but MCP operations are working for the configured project.
- Android Studio still has stale project state from its earlier failed KAPT sync; the successful CLI build and device install used the current on-disk Gradle files. Reload the Gradle project in Android Studio before using its Run action.

## Item rules

- Item description and quantity are mandatory; quantity must be greater than zero.
- Model, part number, and remark are optional.
- Item dates use Android's date picker; units include Nos, Kg, Litre, Meter, Box, Set, Pair, and Other.
- Requester identity is stored once on the request from the signed-in profile and used for every exported item.
- Draft items can be added, edited, and removed. Submitted items are locked until the owner requests changes and reopens the request.

## UI redesign pass (2026-11-07)

- Replaced the blue/teal starter palette with a standards-manual visual direction: warm paper surfaces, standards blue, graphite text, restrained rust alerts, and dark-mode role equivalents.
- Reordered dashboards so member request creation and draft continuation lead; owner requests sort submitted/under-review work before less actionable statuses. Summary counts follow the request list.
- Restyled request rows, inventory item cards, status chips, and dashboard summaries. Item cards now group quantity with its UOM and show the requirement date beside it; optional model, part number, and remark remain optional.
- Preserved the Firebase-backed state, role permissions, request labels/statuses, request history, filtering, export behavior, and keyboard insets.
- Debug APK build passed with `:app:assembleDebug` and installed on connected A015 with `:app:installDebug`.
- Screen capture review is pending: the Android SDK/adb path is outside the current filesystem read boundary, and Android Studio did not expose a running-device preview. No emulator/device screenshot was available to verify visual layout or dark mode in this session.
- Follow-up after feedback that the first pass looked unchanged: rebuilt the dashboard with a prominent organisation header, a large member New request action, a separate Continue draft section, and a prioritized owner review queue. Owner filters are collapsed behind Filter requests so they do not push requests off the first screen; summary counts and join-code actions follow the queue.
- Rebuilt and reinstalled this follow-up on A015 with `:app:assembleDebug` and `:app:installDebug`.

## Remaining UI setup / limits

- The concept-seed direction assignment ran in degraded mode because the external roll service was unavailable; the Standards manual candidate was assigned and applied under the user's earlier auto-mode instruction. No challenger catalog or quality-bar cards were available.
- Google Sheets export remains unconfigured as recorded above.

## PR Raised and shared Inventory workflow (2026-11-10)

- Added the `PR_RAISED` request state between approval and completion. Only the group owner can move APPROVED to PR Raised or PR Raised to COMPLETED; the details screen asks the owner to confirm the ordered items have been received before completion.
- Completing a PR Raised request now writes the COMPLETED status, status-history transition, and one deterministic group Inventory document per request item in the same Firestore transaction.
- Added group Inventory reads for all members, per-entry Taken/Available quantity counters, and transactional counter updates bounded between zero and the received quantity.
- Added an Inventory destination to the group dashboard and updated status labels, request ordering, pending counts, modification reopening, and filters for PR Raised.
- Firestore target confirmed as the Standard `(default)` database in `asia-south1`. Rules pass Firebase MCP syntax validation. Indexes are unchanged; the Inventory listener uses the existing single-field `addedAt` index.
- Firestore rules were deployed successfully through Firebase MCP. Gradle debug build passes. Emulator or live workflow tests were not run; they were not requested. Inventory and status permissions are enforced by Firestore rules.
- Device install was attempted, but Gradle reported no connected devices. The APK is built; install it when A015 is connected.
- Previously completed legacy requests are not automatically backfilled into Inventory; only requests completed through the new PR Raised transition generate entries.
- Added DESIGN.md and .impeccable/design.json from the implemented Material 3 theme and components.
- The Impeccable finish reviewer returned `recapture` because no phone screenshot was available. The app remains installed on A015; visual review is pending a valid device capture.
- Follow-up: diagnosed the Inventory permission message by comparing local and active Firestore rules. Firebase was still serving an older ruleset without the `/groups/{groupId}/inventory` match. Validated and deployed the current Firestore rules through Firebase MCP; deployment succeeded and the active rules now include `PR_RAISED` and Inventory permissions.
- Replaced the all-or-nothing Inventory Taken flag with a shared taken-quantity counter. New inventory rows start at zero taken; older rows without a counter continue to read from their legacy flag until their first adjustment. The +/- step is one whole unit for integer quantities and follows the item's decimal precision for fractional quantities; updates are transactional and clamped from zero through the received quantity.
- Validated and deployed Firestore rules for the counter; active rules verified. `:app:assembleDebug` passed and `:app:installDebug` installed successfully on A015.
- Added a pending quantity selection with repeat-on-long-press +/- controls, a decimal custom input, and explicit Confirm takeout / Confirm return actions. Rebuilt and reinstalled the updated debug app on A015.
- Fixed the repeat gesture lifecycle: the hold-repeat job is canceled on pointer release, so a tap changes the pending quantity once while a hold repeats until released. Rebuilt and reinstalled on A015.

## Global assets and home navigation (2026-11-10)

- Replaced the signed-in organisation chooser layout with Material 3 bottom navigation for Create Organisation, Join Organisation, and Assets. Existing groups remain available from the Create tab and open their existing request dashboard.
- Changed asset ownership and visibility to shared folders across authenticated users, independent of organisation membership. The shared hierarchy is `sharedAssetSections/{sectionId}/lines/{lineId}/machines/{machineId}/spares/{spareId}`.
- On first use, existing per-user asset records are copied into shared folders and left intact. The asset screen opens at section folders, then Lines, then machines; users add machines inside a selected Line.
- Machine identity is manufacturer, model, manufacturing year, and serial number. Matching submissions in the same Line merge distinct spare numbers into the existing machine.
- The Add asset flow chooses or creates a Section and Line, then opens that Line's machine list. Multiple machines can live under one Line; each machine stores its model, manufacturer, manufacturing year, serial number, and spare numbers.
- Updated Firestore rules for global signed-in reads and writes, including section/line parent validation. Rules validated and deployed through Firebase MCP.
- `:app:assembleDebug --offline` passed. Device install was attempted, but ADB reported no connected devices. On-device end-to-end flow verification remains pending until a device is connected.

## Shared asset editing (2026-11-10)

- Changed the asset directory so signed-in users can add Lines inside shared sections, add/edit machines and spares within Lines, and delete machines from shared folders.
- Updated repository guards and Firestore nested asset rules to allow these authenticated collaborative edits. Public profile identity documents remain user-managed.
- `:app:assembleDebug --offline` passed; Firestore rules validated and deployed through Firebase MCP. Device install was attempted, but ADB reports no connected devices.

## Branded launcher icon and splash (2026-11-11)

- Replaced the default Android launcher artwork with the PrMaterial logo in adaptive icons and legacy density-specific mipmaps.
- Added an Android 12+ branded splash theme using the same logo and warm neutral background; older Android versions fall back to the regular app theme.
- `:app:assembleDebug --offline` passed. Device install was attempted, but ADB reports no connected devices.
