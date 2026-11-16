# ParaWatch: vario height on Apple Watch (skeleton)

An iPhone app reads the vario and sends height and climb on to a watchOS app over WatchConnectivity.

```
Vario --BLE NUS ($LK8EX1)--> iPhone (ParaWatch) --WCSession--> Apple Watch
     \--Wi-Fi GET /api/status--/        ^ FlyGaggle shares the same BLE link
```

## Data sources
| Mode | Where it comes from | Height shown |
|---|---|---|
| Bluetooth | NUS TX `6E400003-…`, `$LK8EX1` baro altitude, climb in cm/s, battery (`src/comms/BleFeed.cpp`) | MSL minus a zero taken on connect, or when you tap **Zero height here** |
| Wi-Fi | `GET http://192.168.4.1/api/status` (or `paravario.local`), fields `agl`, `altMsl`, `vario` (`src/comms/WebUi.cpp`) | the vario's own AGL |

**Bluetooth alongside FlyGaggle:** iOS keeps one link to each peripheral and shares it between apps. ParaWatch first checks `retrieveConnectedPeripherals` and reuses the link FlyGaggle already has, so it doesn't use up the vario's second client slot.

**Wi-Fi caveat:** when the phone joins the vario's access point, it usually has no internet on Wi-Fi, and FlyGaggle needs internet. iOS normally keeps mobile data going for internet traffic, but test this. Bluetooth is the safer choice in flight.

## Build (needs a Mac)
1. Run `brew install xcodegen`.
2. Run `cd ios-watch && xcodegen`, then open `ParaWatch.xcodeproj`.
3. Set your Team and replace `com.example.parawatch` in `project.yml`.
4. Run on a real iPhone with a paired watch. The simulator has no Bluetooth.

## Next steps / TODO
- Pick a vario by name when more than one is nearby.
- Fall back to `$GPGGA` altitude on a vario with no barometer.
- Send AGL over BLE. One option is a new sentence in `BleFeed::sendVario`, so Bluetooth mode shows true AGL.
- Keep the watch screen on in flight with `WKExtendedRuntimeSession` or a workout session, and add a complication.
- Pick units (m/ft) and add haptics for height alerts.
