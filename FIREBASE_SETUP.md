# Firebase setup

The Firebase project ID is `prmaterial`; the Android application ID is `com.ansh.prmaterial`. A `.firebaserc` file and Firebase CLI configuration are included in the repository.

## Required project configuration

Firebase project setup is complete for the current development build: the Android app is registered, Standard Firestore is in `asia-south1`, Firestore rules/indexes are deployed, and Email/Password and Google sign-in providers are enabled.

The debug signing certificate fingerprints are registered with the Firebase Android app. Register the release keystore SHA-1/SHA-256 fingerprints before distributing a signed release build. `google-services.json` should be refreshed from the Firebase Android app after OAuth client setup changes.

The Android Gradle build applies the Google Services plugin only when `app/google-services.json` exists. No service-account key is used or stored in this application.

## Join code design

The app generates a 10-character cryptographically random code and registers it in the same Firestore transaction that creates the group, owner membership, private group settings, and the owner's group reference. A code collision aborts that transaction and retries with a new code. Joining reads the exact code document and creates the signed-in user's `MEMBER` record in one transaction. Firestore rules prevent clients from listing the code registry, changing roles, or creating an owner record for an existing group.

## Google Sign-In

The app uses Android Credential Manager to obtain a Google ID token and exchanges it for a Firebase credential. Firebase project `prmaterial` has Google sign-in enabled. For local debug builds, the signing certificate fingerprints and Web OAuth client ID are configured. The generated Google OAuth client ID is public client configuration, not a secret.

## Google Sheets

Sheets export is not configured. It requires a registered Android app, OAuth client configuration, Sheets API enablement, and a user-consent flow for the spreadsheet scope. The current app does not request that scope and does not claim Google Sheets export is available.
