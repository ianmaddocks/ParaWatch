# ParaWatch on a Galaxy Watch5 Pro

The vario needs firmware v1.20.0 or later.

## 1. Set up the watch
Pair it with your phone using **Galaxy Wearable** and install its updates.

## 2. Allow installing from the PC
On the watch:
1. **Settings > About watch > Software information**: tap **Software version** until it says developer mode is on.
2. **Settings > Developer options**: turn on **ADB debugging**, then **Wireless debugging**.
3. Put the watch on the same Wi-Fi as the PC.

## 3. Install (PowerShell on the PC)
In **Wireless debugging** tap **Pair new device**. It shows a code and an address. Replace the address below, and type the code when asked:

```powershell
& "$HOME\AndroidTools\sdk\platform-tools\adb.exe" pair 192.168.1.50:37000
```

Go back to the **Wireless debugging** screen. It shows a second address with a different number after the colon:

```powershell
& "$HOME\AndroidTools\sdk\platform-tools\adb.exe" connect 192.168.1.50:41000
```

```powershell
& "$HOME\AndroidTools\sdk\platform-tools\adb.exe" install -r "S:\PlatformIOProjects\ParaWatch\wear\app\build\outputs\apk\release\app-release.apk"
```

Pairing is only needed once. Turn **Wireless debugging** off afterwards to save battery. The app does not expire.

## 4. First run
Open **ParaWatch** and allow **Nearby devices** and **Notifications**. With the vario on, it should show **Connected**.

- Swipe left for wind, again for switches. **Leave with the Home button** (swiping back does not close it).
- The session keeps running after you leave, until **End session**. Use it after landing.

## 5. Test before relying on it
1. **Test buzz**, wearing your flying clothing, with the engine running if you can.
2. **Demo flight**: four buzzes between seconds 12 and 16.
3. With the vario connected, leave the screen off for 30 minutes, then check the reading is still live.
4. Switch the vario off after step 3: no buzz on the ground. (The lost-data buzz only happens in flight.)
5. Repeat the test buzz and demo with **Do Not Disturb** on, to see whether it silences them.
6. Note the battery before and after an hour.
7. Try **Water lock** to stop gloves and sleeves pressing the screen.

If Samsung battery saving stops the data, set the app's battery use to **Unrestricted** (Settings > Apps > ParaWatch > Battery, if your watch offers it).

**Until 1 to 3 pass, treat the climb alert as untested.**

## Building again
```powershell
$env:JAVA_HOME = (Get-Item "$HOME\AndroidTools\jdk-17*").FullName; & "S:\PlatformIOProjects\ParaWatch\wear\gradlew.bat" -p "S:\PlatformIOProjects\ParaWatch\wear" :core:test :app:assembleRelease
```

A new PC needs `wear\local.properties` with the line `sdk.dir=` followed by the Android SDK folder.
An install file built on GitHub is signed with a different key: uninstall the app from the watch before switching to or from it.
