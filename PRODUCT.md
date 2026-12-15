# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Organisation owners who coordinate purchasing and inventory needs, and organisation members who submit item requirements for the owner to review.

## Product Purpose

PrMaterial helps an organisation collect itemized procurement requests, manage their review and fulfillment status, and consolidate open requests into an Excel report. Success means owners can see and act on member requirements while members can submit and track their own requests.

## Positioning

PrMaterial organizes requests through owner-created groups and unique join codes, then keeps each request's item list, requester identity, and status history together for review and export.

## Operating Context

Owners create an organisation and share its join code. Members join with that code, create multi-item requests, save drafts, review, and submit. Owners review requests, change statuses, or request changes that reopen a request for member edits. Members can track their request history and updated statuses. Owners export open requests to Excel; drafts and completed requests are excluded from that export.

## Capabilities and Constraints

- Native Android application built with Kotlin, Jetpack Compose, Material 3, MVVM, and Clean Architecture. The signed-in home has bottom navigation for Create Organisation, Join Organisation, and Assets.
- Firebase Authentication supports email/password and Google sign-in. Cloud Firestore stores profiles, groups, memberships, requests, status history, and an app-wide asset directory. Assets are visible to authenticated app users and are independent of organisation membership.
- Group roles are owner and member. Owners manage group operations and request statuses; members edit drafts and submit requests. Submitted requests are immutable to members until an owner requests changes and reopens them.
- The owner dashboard opens with Inventory and Requests folders. Requests leads to a searchable member list, then that member's full request history. Owners review requests from the member who made them; a separate "Other requests" list is not needed because each member folder includes every status.
- Request statuses are DRAFT, SUBMITTED, UNDER_REVIEW, APPROVED, PR_RAISED, REJECTED, and COMPLETED. Owners alone approve, reject, mark PR Raised, and complete requests. PR Raised means the approved items have been ordered; Completed is recorded by the owner after receipt.
- Each request can hold multiple items. Item description and quantity are required; model, part number, and remark are optional. Requester identity is stored at request level and populated from the authenticated profile.
- Excel reports include open requests and preserve item-level attribution. Completed requests remain available in the app's history. Google Sheets export is not configured.
- When an owner completes a PR Raised request, each original item is copied atomically into the group's shared Inventory with its quantity, UOM, requester, and source request. Inventory is organized into PU Belts, Bearing, and Spares sections. All group members can see each entry, choose a takeout or return amount with repeatable +/- controls or custom decimal input, and confirm the adjustment. The tally is bounded from zero to the received quantity, so remaining stock is visible without marking the whole request line taken.
- Assets are organized into shared section folders, then Lines, then machines. Users add machines inside a Line; machine identity (manufacturer, model, year, and serial number) is checked within that Line. When another user submits the same machine, its spare numbers merge into the existing record without duplicates. Existing per-user asset records are copied into the shared folders on first use while originals are retained.
- Deleting an organisation deactivates access and hides it from the owner's list; existing Firestore records are retained.
- Firebase project: `prmaterial`; Android application ID: `com.ansh.prmaterial`.
- Keyboard insets must keep form content usable when the on-screen keyboard is open.

## Brand Commitments

The product name is PrMaterial.

## Evidence on Hand

The Android application, Firestore schema and security rules, Firebase setup documentation, and Excel export implementation are present in this repository. No testimonials, customer claims, adoption figures, or external proof materials have been provided; future work must not invent them.

## Product Principles

- Keep organisation ownership and member permissions explicit and enforce them in Firestore rules.
- Preserve the requester and status history throughout the request lifecycle.
- Make it easy to assemble several required items into one reviewable request.
- Export only actionable open requirements while retaining completed requests in history.
