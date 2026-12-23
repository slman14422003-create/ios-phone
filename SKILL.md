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
- Recents did not refresh until the screen was touched: AppData.guardCalls polls a cheap call-log fingerprint (CallLogRepository.stamp) every 1 s while RESUMED and reloads on change; observer debounce 250 -> 100 ms.
- Back from the search screen now closes search (and Back from Keypad returns to Recents) instead of leaving the app: BackHandler in PhoneContent (PhoneShell.kt), lower priority than RouteLayer's handler.
- Keypad tone is tied to the system: ToneGenerator on STREAM_SYSTEM at full scale, still honours "Dialing keypad tone" and "Touch feedback"; own "Key tone volume" slider, AppSettings.keyVolume and key_volume strings removed.
- Recents/Search showed old contact names after editing a contact until a scroll or leaving the app: AppData.index/idIndex were plain vars, so rows calling contactFor() never recomposed; they are now mutableStateOf.

- Side/power button (iOS behaviour): PowerButtonController (800 ms double-press window) fed by PowerButtonAccessibilityService (primary, key events passed through except the 2nd press of a decline double press) and ScreenStateFallback (SCREEN_OFF/ON + proximity guard, registered by CallService). Ringing: 1st press silences immediately (CallService.silenceByUser), 2nd press within the window declines. Active: 1 press hangs up unless AppSettings.preventLockToEndCall. Settings > Call settings: Incoming call style (Auto/Buttons/Sliders) and Side Button section.
- Ringing screen: SlideToAnswer.kt (slide to answer / slide to decline, RTL aware). CallUi.slide: 0 buttons, 1 answer slider, 2 both. Automatic = both sliders (decline + answer) while keyguard is locked.
- Active-call grid now matches iPhone: Speaker | Add Call (FaceTime slot) | Mute, then More (Hold/Message/Merge) | End | Keypad.

- Audit round (data layer, smoothness, navigation between the three apps):
  - Shared core (identical in all three apps, keep it so): ContactCache sets PRAGMA synchronous=NORMAL (WAL), full comparison runs at most every 120 s (30 s on resume, 20 s after a provider change) instead of every 3-30 s, guard tick 12 s; SuiteBridge.ACTION_WARM + warmPeers() starts the other suite apps' processes (throttled to once per 90 s, from ContactCache's resume hook) so hopping between Phone, Messages and Contacts hits a warm process; SplashGate holds the splash at most 600 ms when the app was opened by a peer (hero/push extras).
  - Phone: AppData call-log poll 1 s -> 3 s (observer still reacts at once), contacts safety scan 10 s -> 45 s (ContactCache already reports changes). RouteLayer (ui/common/Nav.kt): interactive back gesture for the first page above the base screen (PredictiveBackHandler; the page follows the finger, cancel springs back, release finishes the slide with the normal curve, no second animation after pop); deeper pages keep the animated pop. The gesture is off while Nav.returnOnEmpty is true (page opened from another suite app): there the plain pop returns to the caller, otherwise the base screen under the page flashes before the hand-back.

- Navigation hand-back (Phone/Contacts Nav.pop): when the last page was opened by another suite app (returnOnEmpty) the page is no longer removed before finish(); removing it slid the page away and showed this app's own base screen (the contacts list) for a moment before the caller appeared. Now the window's pop animation alone does the hand-back.
- Phone SIM: SimManager serves the SIM list from memory (refresh in the background after 5 min, immediately on a subscription change via OnSubscriptionsChangedListener; an empty list is re-read after 3 s); warmed from PhoneApp.onCreate. Before, the list was re-read on the main thread every 15 s, so the first call tap after that stalled the UI. Menu blur radius moves in steps of 7 (PhoneShell, ContactsShell, ContactsScreen) so the full-screen blur is not re-rendered every frame while a menu or the SIM picker opens. InCallScreen seeds the caller name from ContactLookup.peek so the ringing screen shows the name on its first frame.

- Back gesture and the base screen: Nav.backProgress mirrors the drag; the shell's parallax and dim use min(pushed, 1 - backProgress), so the list under the page follows the finger and does not jump or slide in a second time after the page is gone. After a committed gesture the drag value is reset only once the base slide has finished (or at once if a new page is pushed).

- Full scan round (all three apps, by pattern): no runBlocking / commit() / GlobalScope; lazy lists are keyed; list transforms are remembered; receivers use goAsync; contact/call queries run off the main thread. Fixed what the scan did find: SuiteBridge.warmPeers runs its signature checks on a background thread (it is called from the main-thread resume hook).
- Phone: release builds strip Log.v/d/i/w (proguard-rules.pro); blocked-number picker rows are keyed.

## Notes
- Outgoing/Incoming filters were removed with the filter menu.
- Not compiled in the sandbox (no Gradle/network): build in CI and fix any compile errors first.

## Round: iOS 26/27 Recents menu, Liquid Glass, scroll lag
- Recents header now matches the iOS 26 screenshot: glass Edit pill, centered "Calls" title (Unified), round glass filter button (three shortening lines) with the menu: Classic/Unified layout picker (phone sketches + radio), Calls / Missed / Spam filters with a check mark, Manage Filtering. Files: ui/calls/RecentsMenu.kt, CallsScreen.kt. This supersedes the earlier "All/Missed segmented control" and "filter menu removed" notes.
- Layout setting AppSettings.recentsLayout (0 Classic, 1 Unified, default Unified). Unified = favourites tiles row (starred contacts) + "Recents" section + round call button per row (row tap opens details); tab bar Calls/Contacts/Keypad + search button. Classic = large "Recents" title + search field, (i) button per row (row tap calls); tab bar Favorites/Recents/Contacts/Keypad (FavoritesScreen.kt), no separate search button. Tabs are TabSpec ids in PhoneShell (0 recents, 1 contacts, 2 keypad, 4 favorites). The earlier rejection was of a docked 5-tab bar; the 4-tab pill is the Classic layout of the screenshot.
- Spam filter uses CallIntel.spamNumbers (toggle AppSettings.spamDetection). Manage Filtering page: Route.ManageFiltering / ManageFilteringScreen (layout, spam detection, silence unknown callers, blocked numbers).
- iOS 27 Liquid Glass slider (Settings > Liquid Glass, AppSettings.glassClarity 0 clear .. 1 tinted) scales the tint of every glass surface (Glass.kt clarityFactor).
- Glass.kt: liquidEdge() specular rim + sheen on glass buttons, bars, menus and the tab lens; interactive press (swell 1.1x, light up, soft bounce) on GlassIconButton / GlassTextButton / GlassCircleButton; GlassMenu and the Recents menu now really animate out (the old exit never ran) and open as a spring from the corner of their button.
- Scroll lag fixes (Recents): core Hero.heroAnchor uses onPlaced instead of onGloballyPositioned (it fired for every row on every scroll frame; core is shared, copy the same change into the other suite apps); swipe action buttons are composed only while a row is moved; animateItem without fades; CallGroup is @Immutable; isScrollInProgress read in a snapshotFlow instead of composition; phone number formatting pre-warmed off the main thread; IosType no longer allocates a Set per text style.
- Not done on purpose: Call Context (needs Apple Intelligence + Mail data), Call Screening / Hold Assist (need an audio screening service). Not compiled in the sandbox: build in CI first.

## Motion pass (shared core, identical in all three apps)
- core Motion: pushF()/pushOffset() are critically damped springs (stiffness 400, thresholds 0.0015 / 1px) so pushes and gesture releases keep the finger velocity; PushMs 380 (XML window anims too); BackVelocity tracks predictive-back / edge-swipe speed; Tier.low(context) flags weak devices (low RAM, memoryClass <= 128, <= 4 cores).
- Weak devices: no full-screen blur behind menus (dim only), no tab cross-fade, no backdrop cross-fade in calls, animated call backdrop frozen.
- Phone/Contacts Nav: spring slides, no full-page fade on parallax, release uses gesture velocity. Shells: pushed parallax uses the same spring, blur steps of 10, bottom bar slides with the push spring.
- CallBackdrop: gradient brushes cached per size (drawWithCache), blobs drawn as translated circles instead of 3 full-screen rects per frame.
- Messages: edge swipe uses VelocityTracker (fling closes), no coroutine dispatch per drag event, menus open after 1 frame instead of 2, chat open waits at most 240 ms, per-row coordinates via onPlaced, core Hero.kt synced.
- Not compiled in the sandbox: build in CI and fix any compile errors first.

## Navigation and swipe pass
- Phone/Contacts RouteLayer: one Animatable (nav.progress) drives the first page slide, the base parallax and the dim for button back, edge back and push; AnimatedContent only animates depth 1 <-> 2+ page swaps. No skip flag, no timed reset.
- Swipe actions on call rows (Phone) and conversation rows (Messages) removed on purpose (too sensitive); the same actions stay in the long-press menus and edit mode.
- Contacts editor uses the detail screen palette (gradient backdrop, translucent cards, glass buttons, DetailAvatar).

## Shared glass setting
- core/SuiteGlass holds the Liquid Glass clarity value; changing it in one app saves it and sends it to the other two through SuiteBridge (ACTION_GLASS), debounced while the slider moves.


## Round: avatar blur-up, scroll lag, shared design, baseline profile
- Photo drawn twice (initials/thumbnail first, real photo after): fixed in core/AvatarPhotos.kt, one loader for all three apps (Avatar.kt in Phone and Contacts, Avatar in Messages Components.kt now call it). Cache keyed by contact (thumbnail and display photo share an entry), so the list thumbnail is the blurred placeholder of the detail photo, which comes into focus (AvatarPhotoImage) instead of popping in. A cached photo is on screen in the first frame (no initials flash). Hero hop: Hero carries a ~4 KB JPEG preview (heroOf fills it, HeroHost.accept seeds the cache) so the Contacts / Messages landing screen draws the photo blurred on its first frame, in both the flying overlay and the real avatar. ContactCache.notifyChanged marks only the changed contacts stale (old image stays until the new one is decoded).
- Decode pool: 3 threads, requests nobody waits for any more are dropped before decoding, one provider stream per photo (was two). Detail screens use photoUri (display photo) with thumbUri as fallback; Phone sends photoUri ?: thumbUri in the hero.
- Phone Recents scroll: VectorPainters hoisted once per list (RowIcons), row text styles remembered, SimMenu/QuickMenu only called while open, animateItem only while editing, iOS fling (core IosScroll, UIScrollView 0.998/ms). CallDetailScreen: spam heuristic moved off the main thread (it ran during the push animation).
- Contacts list: rememberCaller() (ActivityResultLauncher registration) and 3 stringResource calls were per row; now once per screen. animateItem only while selecting, QuickMenu only while open, iOS fling. Messages conversation list uses the iOS fling.
- Design/motion (core, identical in all three apps): Motion has Apple springs (apple/smooth/snappy/bouncy/interactive, stiffness = (2*pi/response)^2) and press/menuIn/pop/layout/bubble/knob are expressed with them; LiquidGlass.kt holds IosDesign tokens (CardRadius 26 dp for grouped cards, menu/sheet/tile radii, glass fills, shadows) and the single liquidRim implementation (adds an inner shade for thickness); Phone/Contacts liquidEdge and Messages liquidEdge delegate to it; pressable / springPress use Motion.press() and 0.95 / 0.94 scale. Grouped cards in Phone, Contacts and Messages settings/detail screens use IosDesign.CardRadius.
- iOS 27 reference (checked on the web): no redesign, refined Liquid Glass (readability, translucency slider clear..tinted, sharper icon layers). The slider already exists (SuiteGlass).
- Baseline profile: new :baselineprofile module per app (BaselineProfileGenerator: cold start, fling both ways, tabs, push/pop), androidx.baselineprofile 1.3.4 (root plugins, app consumer block with dexLayoutOptimization, saveInSrc), BENCH=true only in the plugin's nonMinifiedRelease variant, workflow .github/workflows/baseline-profile.yml (manual, Gradle managed device pixel6Api34). Run it once, commit app/src/**/generated/baselineProfiles. Macrobenchmark: scrollNoProfile vs scrollWithProfile added to :benchmark.
- Not compiled in the sandbox (no Gradle / network): run the Build workflow first and fix any compile error; then run Baseline profile.

## Favorites, dropdowns, direct call (shared across the three apps)
- core/ContactPrefs: per-contact favorite action (call/message/video/mail + number) and preferred SIM, stored in SharedPreferences and mirrored to the other two apps through SuiteBridge.ACTION_PREF. core/SuiteBridge gains stamp()/verified() for trusted explicit intents.
- Contacts AppData.contactById/contactFor read the contacts state, so the detail screen recomposes when a contact changes (favorite star no longer waits for re-entering the contact).
- Contacts detail: Message/Call/Video/Mail circles open an anchored dropdown when there is more than one number/address; number rows call at once; star icon removed from the number row; Add to Favorites opens an action dropdown (Message, Call, Video, Email, then the number); the SIM chip choice is saved per contact.
- Call path (Contacts and Phone): no SIM sheet any more. Order: chip SIM, contact SIM, default SIM setting, system default account, first SIM. SimPicker removed from both apps.
- Phone: favorites (tiles and Classic tab) run the saved action and show its icon; QuickCallActivity places a call for a trusted suite sender.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 2: names, glass avatar, springs
- Text letter-spacing is never negative (Arabic names were clipped); no-photo avatars are translucent glass from the first frame, also in the Hero flight.
- core Motion.push() and the Hero flight are springs (Motion.pushF); banner, in-call, keypad and shell transitions use Motion.smooth/snappy/pop instead of tween. Fades and colours stay tweens.
- Number dropdown keeps a 14dp edge margin (ClampedBelowProvider edgePx) and shows number plus label.
- mailto uses Uri.fromParts.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 3
- core LiquidGlass.liquidRim: inner lensing band, zero-size guard; Contacts detail crash fix is in the Contacts app (see its SKILL.md).

## Round 4: elastic press
- core ElasticPress.kt: Modifier.elasticPress swells under the finger, stretches and shifts toward it, and springs back with a small overshoot (Motion.apple response .22/.6 in, .42/.5 out); it only observes pointers, never consumes.
- Used by PadKey (Phone keypad and in-call pad) and by the glass buttons in all three apps.
- Not compiled in the sandbox: build in CI and fix any compile error first.

## Round 5: liquid glass lens, spring switch
- core/glass: original Kotlin GlassView/GlassSource/Glass (live blur, 1.5x saturation, refraction lens API 33+, specular rim). Only the AGSL shaders are third-party: Kyant backdrop, Apache-2.0 (glass/NOTICE.txt). No GPL code. Default quality Light; Glass.setQuality(QUALITY_FULL) for the seven-band lens.
- Phone and Contacts: the activity content sits in a GlassSource and GlassBox draws a GlassView over it instead of BlurView (call backdrop in Phone still uses BlurView). Messages has no source/chrome split yet, so it keeps its own snapshot glass.
- core SpringSwitch: knob stretches on touch, follows the finger, settles with a spring; used by IosSwitch in all three apps.
- PadKey digit uses a fixed line height so every digit sits on the same line.
- Not compiled in the sandbox: build in CI and fix any compile error first.
