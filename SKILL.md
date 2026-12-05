---
name: ios-phone-progress
description: Progress log for the ios-phone Android project (com.iosphone.app). Read before continuing any task on this project.
---

# ios-phone progress

## Done
- Recents screen (CallsScreen.kt): title "Recents", Suggested and Favorites rows removed, gear and filter icons removed, centered All/Missed segmented control next to Edit, outgoing handset icon left of the name for outgoing calls only, long-press on the title opens Settings.
- Bottom bar is the original iOS 26 floating glass pill (3 tabs: Recents, Contacts, Keypad) plus separate floating search button. User explicitly rejected a docked 5-tab bar; do not reintroduce it.
- Voicemail screen (VoicemailScreen) still exists but has no entry point since the filter menu was removed.
- Nickname search added (Contact.nickname, ContactsRepository, ContactSearch).
- Incoming-call popup (CallBanner.kt) redesigned: takes color from the incoming call look (gradient of backdropColors + dim, palette text/accept/decline colors).
- CallLook.systemColors: "Follow System Colors" toggle in Call Style > Background; uses Android/Samsung system accent palette (system_accent1/2/3) in backdropColors for both full screen and popup.
- Incoming-call heads-up notification (res/layout/notif_incoming.xml): number/name is one line with auto-sizing text (ellipsis fallback), buttons 40dp, minHeight 64dp, so the number no longer wraps to two lines and the accept/decline buttons are no longer clipped.
- Instant contact sync: SuiteBridge.ACTION_CONTACTS_CHANGED + Handler.onContactsChanged; PhoneBridge calls ContactCache.syncNow(); ContactCache debounce 120ms (max wait 800ms). core/ is identical in ios-phone and ios-contacts, keep it so.

## Notes
- Outgoing/Incoming filters were removed with the filter menu.
- Not compiled in the sandbox (no Gradle/network): build in CI and fix any compile errors first.
