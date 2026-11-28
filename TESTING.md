# Testing, quickest first

Stop at the first failure and send Claude the full text of the error.

| # | Test | Needs | Time | Proves |
|---|---|---|---|---|
| 1 | `sh run_tests.sh` | Mac | 1 min | packet decoding, alert rules, demo, data-loss warning |
| 2 | `xcodegen`, open, run on a **watch simulator** | Mac | 5 min | it compiles; screens and swiping |
| 3 | In the simulator: screen 3 > **Demo flight**, swipe back | Mac | 1 min | display, "ALERT ARMED", DEMO banner |
| 4 | Install on the watch (INSTALL.md), then **Demo flight** | watch | 15 min+ | four buzzes, felt on the wrist, between seconds 12 and 16 |
| 5 | `python3 Tools/ble_check.py --audio` | vario on v1.20.0 | 3 min | firmware packets, rate, audio switch, climb noise |
| 6 | Watch connected to the vario | watch, vario | 5 min | live height and climb; audio toggle; lift the vario 1 m and see it |
| 7 | `python3 Tools/bench_flight.py` | test firmware | 10 min | the whole chain: arming, buzz, no false buzz, data-loss buzz |
| 8 | FlyGaggle and the watch connected together | phone, vario | 5 min | both Bluetooth places work |

Do 1 to 3 before setting up the watch: they need no Apple account.

`ble_check.py` needs `pip3 install bleak` (in a virtual environment if pip refuses:
`python3 -m venv .venv && . .venv/bin/activate`), and Terminal must be allowed to use Bluetooth.
Run it with the watch app closed if the phone is also connected: the vario takes two connections.

For step 6, with the wrist lowered for 5 minutes the reading should still be live when you raise it.

## Not covered by any test
- Real rotor, prop wash, turbulence and vibration: the trigger level is only proven in flight.
- How long the watch battery lasts with a session running.
- A touch-and-go counts as a new flight: alerts return 2 minutes after the next take-off.
- If the vario decides you have landed (near-zero ground speed, low and level, into a strong wind), alerts stop.
