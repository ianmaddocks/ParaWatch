# Install ParaWatch

## 0. Before you start
**On the Windows PC:** update the vario firmware so it has the watch service. Join the PC to the vario (or the shared network), then in the vario project run:

```bash
pio run -e release -t upload
```

**Bring to the Mac:**
- A Mac running **macOS Tahoe 26.6 or later** (needed by Xcode 27). With an older macOS, use the newest Xcode it supports, provided that covers your watch's watchOS version.
- Your iPhone, the Apple Watch paired to it (**watchOS 10 or later**), and a cable from iPhone to Mac.
- Your Apple ID.

Update macOS, iPhone and watch first, and charge the watch above 50%. Allow a few hours: Xcode is a large download and the first watch connection is slow.

## 1. Set up the Mac
1. Install **Xcode** from the Mac App Store. Open it, accept the licence, and add the **watchOS** platform when asked.
2. Install **Homebrew** using the command at <https://brew.sh>, then follow the "Next steps" it prints.
3. Install the tools:

```bash
brew install xcodegen git gh
```

4. Get the code (the repository is private, so sign in first):

```bash
gh auth login
```

```bash
gh repo clone ianmaddocks/ParaWatch
```

5. Test the alert logic, then create the Xcode project:

```bash
cd ParaWatch && swiftc Sources/WatchPacket.swift Sources/ClimbAlert.swift Tests/main.swift -o /tmp/pwtest && /tmp/pwtest
```

```bash
xcodegen && open ParaWatch.xcodeproj
```

The test should end `ALL PASSED`.

## 2. Prepare iPhone and watch
1. Connect the iPhone to the Mac and tap **Trust**.
2. Keep the watch on your wrist, unlocked, near the iPhone. Mac and iPhone on the same Wi-Fi.
3. In Xcode open **Window > Devices and Simulators** and wait for the watch to appear.
4. Turn on **Developer Mode** on both, then let them restart: **Settings > Privacy & Security > Developer Mode** (on the watch: in its own Settings app). The option appears only after Xcode has seen the device.

## 3. Build and install (direct from Xcode)
1. Xcode **Settings > Accounts**: add your Apple ID.
2. Select the **ParaWatch** target > **Signing & Capabilities** > choose your **Team**.
3. At the top of the window choose your Apple Watch as the run destination.
4. Press **Run** (Cmd+R).
5. If the watch says the developer is untrusted, trust it under **Settings > General > VPN & Device Management**.
6. On the watch, allow **Bluetooth** and **Health**.

| Account | App keeps working for |
|---|---|
| Free Apple ID ("Personal Team") | **7 days**, then press Run again |
| Apple Developer Program (paid, yearly) | up to a year |

If signing fails with a message about **HealthKit**, a free account is not enough and you need the paid programme. (I could not confirm either way from Apple's pages.)

## 4. Check it on the bench
1. Power the vario. The watch should show **Connected**; height and climb appear.
2. Screen 3: **Test buzz** should tap your wrist. **Vario audio** off and on: the vario says so.
3. Lower your wrist for a few minutes, raise it: the reading is still live.
4. The climb alert cannot be tried on the ground: it needs 2 minutes of flight. The logic is covered by the test in step 1.5.

**First flights:** treat it as a trial. Note false and missed buzzes and adjust **Climb trigger**.

**Before take-off:** open ParaWatch and check the screen does not say "No session". Consider turning off other notifications (Do Not Disturb), so a tap on the wrist means a climb. Water Lock stops swiping while it is on.

**After landing:** screen 3 > **End session**, or the app keeps using battery.

## 5. Optional: TestFlight
TestFlight installs without a cable and without publishing on the App Store. It needs the **paid** programme; each build expires after 90 days. Internal testers (you) do not wait for App Review. Do this after step 3 works.

The project from `xcodegen` may be rejected on upload, because App Store Connect expects the wrapper that Xcode's own watch-only template creates. So:
1. Xcode **File > New > Project > watchOS > App > Watch-only App**, name `ParaWatch`.
2. Replace its Swift files and asset catalogue with this repository's `Sources` and `Resources`.
3. In **Signing & Capabilities** add **HealthKit**, and **Background Modes > Workout processing**.
4. In **Info** add the three usage descriptions from `project.yml` (Bluetooth, Health share, Health update).
5. At <https://appstoreconnect.apple.com> create a new app with the same bundle ID.
6. Choose **Any watchOS Device**, then **Product > Archive > Distribute App > TestFlight Internal Only**.
7. In App Store Connect add yourself as an internal tester. Install **TestFlight** on the iPhone and install the watch app from it.

## Troubleshooting
| Problem | Try |
|---|---|
| Watch not listed or "preparing" | Unlock it, keep it on the charger near the iPhone, restart watch, iPhone and Xcode |
| "Bundle identifier is not available" | Change `PRODUCT_BUNDLE_IDENTIFIER` in `project.yml`, run `xcodegen` again |
| Compile error | The code has not been compiled yet: copy the error text to Claude |
| "Searching" never ends | Vario on? Only two Bluetooth devices can connect at once |
| "Update vario firmware" | Do step 0. If already done, turn watch Bluetooth off and on |
