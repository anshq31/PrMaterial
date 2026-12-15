# PrMaterial UI direction

## Product and audience

PrMaterial collects members' item requirements into owner-reviewable requests and an exportable open-requirements report. Owners and members use it during routine purchasing coordination, often while moving between messages, storerooms, and supplier follow-up.

## Grounded visual systems considered

1. Indian Railways freight waybills — familiar sequential item and sender attribution; cream stock, ink blue and vermilion, compact sans with tabular figures, and a clear waybill sequence.
2. Government procurement tender notices — formal accountability and explicit fields; pale paper, dark blue and black, restrained sans, and disciplined sections.
3. Pharmacy batch labels — quick scanning of units, dates and traceability; white stock with dark green and amber, utilitarian sans, and sharply grouped batch facts.
4. Bureau of Indian Standards specification manuals — precise measurements, units and traceable revisions; warm white, standards blue, graphite and signal rust, a clear sans with tabular numerals, and measurement pairs that read as one specification.
5. Textile mill sample cards — compare several material requirements at once; natural paper and saturated swatch colors, editorial sans, and grouped samples.
6. Registered-post delivery slips — explicit sender, destination and handoff state; pale stock, blue ink and red accents, compact sans, and a visible transfer trail.
7. Cooperative society annual accounts — shared responsibility across a group; paper white, forest green and muted gold, readable book typography, and totals tied to their source rows.

## Chosen direction: Standards manual

The seed assigned candidate 4. The remote roll service was unreachable, so the assignment ran in degraded mode without challenger catalog options. Auto mode is active; this assignment is the build direction.

- **World:** A contemporary BIS specification manual translated into Material 3. Warm white surfaces, deep standards blue for primary actions and shell accents, graphite text, and signal rust only for attention. Roboto remains the native Android face; tabular figures are reserved for quantities, counts, and dates. Material 3 owns navigation and controls.
- **First viewport:** The selected organisation and role are clear at the top. Members see New request and any drafts to continue before request history. Owners see submitted and under-review requests before summary counts, member controls, and export. Request rows expose status, owner/member attribution, item count, and last update.
- **Visitor path:** Open a request or continue a draft, review its inventory items, submit or act on owner status controls, then return to the same request list.
- **Signature interaction:** Inventory specifications pair quantity and unit as a single, high-legibility value line with the requirement date directly beside the item identity. The pattern carries through draft editing, review, details, request rows, and Excel-ready content.
- **Cross-surface reach:** The same quantity-and-unit notation, section hierarchy, status colors, field labels, and paper/ink contrast apply to authentication, group setup, dashboards, request editing, review, details, member lists, dialogs, and dark mode.
- **Honest risk:** A standards-manual look can feel formal. Keep it warm and direct, use the supplied product language, and preserve familiar Compose and Material 3 interactions.

## Implementation contract

- Keep every current workflow, label, role boundary, data value, and request status.
- Do not create sample organizations, requests, counts, or attribution.
- Keep the app native, compact-width friendly, usable at larger font sizes, and safe under system bars and the keyboard.
- Preserve dynamic Firestore data and existing view-model/repository boundaries.
- Do not imply Google Sheets export is configured.
