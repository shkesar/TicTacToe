# Answers for the store forms

Keep these in step with [privacy.html](../../composeApp/src/wasmJsMain/resources/privacy.html) and [PrivacyInfo.xcprivacy](../../iosApp/iosApp/PrivacyInfo.xcprivacy). If the app starts collecting anything new, update all four together.

What the app sends off the device, and only when a player uses Online mode:
- an anonymous Firebase account ID (random; no name, email or phone)
- the room: code, both players' anonymous IDs, board, turn, scores, round, last update time

Rooms are deleted when the creator leaves, or by the daily cleanup within 24 hours of the last move. There are no ads, analytics, crash reporting or in-app purchases.

## Google Play: Data safety

| Question | Answer |
| --- | --- |
| Does your app collect or share any of the required user data types? | Yes |
| Is all of the user data encrypted in transit? | Yes |
| Do you provide a way for users to request that their data is deleted? | Yes: rooms are deleted automatically, and the privacy policy gives a contact. |
| **Personal info › User IDs** | Collected, not shared. Not processed ephemerally. Optional (only for Online). Purpose: App functionality. |
| **App activity › Other actions** (gameplay in a room) | Collected, not shared. Not processed ephemerally. Optional. Purpose: App functionality. |
| Everything else (location, contacts, device IDs, financial, health, messages, photos, audio, files, calendar, web history, app info and performance) | Not collected |

Note: the anonymous ID is created by Firebase Authentication, which Google lists as a user ID, not a device ID.

## Google Play: other App content forms

| Form | Answer |
| --- | --- |
| Privacy policy | https://shkesar.github.io/TicTacToe/privacy.html |
| Ads | No, the app does not contain ads |
| App access | All functionality is available without special access |
| Content rating (IARC) | Category: Game (puzzle/board). No violence, fear, sexuality, gambling, drugs, language or crude humour. Users can interact: **No** chat or user-generated content; online play only exchanges moves with someone the player shared a room code with. No purchases. No location sharing. Expected: Everyone / PEGI 3. |
| Target audience | Decision for the owner: selecting any age under 13 brings the Families policy into play. |
| News app | No |
| Government app | No |
| Financial features | None |
| Health | None |

## App Store Connect: App Privacy

| Question | Answer |
| --- | --- |
| Do you or your third-party partners collect data from this app? | Yes |
| **Identifiers › User ID** | App Functionality. Not linked to the user's identity. Not used for tracking. |
| **User Content › Gameplay Content** | App Functionality. Not linked to the user's identity. Not used for tracking. |
| Everything else | Not collected |

## App Store Connect: other

| Field | Answer |
| --- | --- |
| Age rating | Answer "None" to every content question. Unrestricted web access: No. User-generated content / messaging: No. Gambling: No. Expected: 4+. |
| Export compliance | Handled by `ITSAppUsesNonExemptEncryption = false` in Info.plist (HTTPS only). |
| Content rights | No third-party content |
| Category | Primary: Games; subcategories Board, Puzzle |
| Availability | All countries and regions except China mainland, which needs a game licence number |
| EU Digital Services Act | Non-trader, unless the owner sells or plans to earn from the app |
| Sign-in required for review | No |
| Review notes | "Online mode: tap Create room on one device and enter the 8-character code on another (or a simulator) to play. All other modes work offline." |
