# ParaWatch

A standalone watch app for the ParaVario flight computer. It connects to the vario over Bluetooth; no phone app is involved.

- **Samsung Galaxy Watch (Wear OS):** in `wear/`. Follow [wear/INSTALL.md](wear/INSTALL.md).
- **Apple Watch:** in `Sources/`. Follow [INSTALL.md](INSTALL.md), then [TESTING.md](TESTING.md).

Both behave the same, except that the Galaxy app also has a "Screen stays on" switch and **markers round the edge** of the height and wind screens (top = your direction of travel):
- **Green arrow:** towards the landing zone (needs vario firmware newer than v1.20.0; none within 20 m of it).
- **Orange arrow:** where the wind comes from. Turn until it is at the top to head into wind.

Both disappear below 1.5 m/s ground speed or without good data.

## Screens (swipe left)

| Height | Wind | Switches |
|:---:|:---:|:---:|
| <img src="docs/images/height.png" width="220"> | <img src="docs/images/wind.png" width="220"> | <img src="docs/images/switches.png" width="220"> |

*Galaxy Watch5 Pro, demo flight.*

1. **Height above ground**, with climb. On the Galaxy, a bar round the left edge shows climb (green) or sink.
2. **Wind sock** relative to your direction of travel (up), with wind speed and **ground speed**. The sock streams downwind: pointing down the screen is a headwind. It needs at least 1.5 m/s ground speed.
3. **Switches:** vario audio, climb trigger, alert height, quit when landed, unpair vario, rotate screen and more.

## Climb alert
**What it is for:** on your descent to land, a gust has lifted you (or you flared too hard). The buzz tells you to prepare to correct.

Buzzes when all of these are true:
- the vario says you are flying, and have been for more than 2 minutes
- height is below 50 ft (adjustable)
- two readings in a row show a climb of at least 0.3 m/s (adjustable)
- Galaxy app only: you were coming down (0.3 m/s or more) within the 10 seconds before the climb started, so climbs while flying level and low do not buzz

It repeats once a second while the climb lasts. A different (failure) buzz means the data stopped in flight, so **alerts are off until it returns**.

## Know before flying
- **This is an aid, not a safety system.** Do not rely on silence.
- **Height is above take-off** (or above your manually set landing zone), not above the terrain under you. Over higher or lower ground it is wrong by the difference, and so is the alert height.
- A buzz during your landing flare means you flared too much.
- The trigger level has not been tuned in flight. Turbulence, prop wash or hand movement of the vario may cause false buzzes at 0.3 m/s.
- The sock is relative to your **track over the ground**, not where you are facing. In a crosswind you crab, so the two differ.
- Wind shows `--` until the vario has estimated it. Ground speed shows `--` without a good GPS fix.
- The watch takes one of the vario's two Bluetooth places; FlyGaggle takes the other.

## Needs
Vario firmware with the watch service (`src/comms/WatchPacket.h`). Setting: Bluetooth > Watch data rate (default 5 Hz).

| Characteristic | Use |
|---|---|
| `7A1E0002-5D3B-4C8E-9F21-6B0A2D9C4E10` | notify, 20-byte packet |
| `7A1E0003-5D3B-4C8E-9F21-6B0A2D9C4E10` | write `01 mode` (0 off, 1 auto, 2 on) |

The write is not authenticated: anyone in Bluetooth range could switch the vario beeps.
