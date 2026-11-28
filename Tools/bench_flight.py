#!/usr/bin/env python3
"""End-to-end check on the bench: makes the vario believe it is flying, so the watch can be felt.

Needs the vario's TEST firmware (simulated sensors). In the vario project:
    pio run -e test_1 -t upload
and afterwards put the release back:
    pio run -e release -t upload
The simulated flight is written to the vario's flight logs.

Then, on a computer on the vario's network, with ParaWatch open and connected:
    python3 Tools/bench_flight.py                      (or --host 192.168.4.1)

Takes about 4 minutes. Note what the watch does in each phase.
"""
import argparse
import json
import sys
import time
import urllib.parse
import urllib.request

GROUND = 100.0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="paravario.local")
    base = "http://" + ap.parse_args().host

    def get(path):
        req = urllib.request.Request(base + path, headers={"X-HIL": "1"})
        with urllib.request.urlopen(req, timeout=8) as r:
            return json.loads(r.read())

    def sim(**kv):
        get("/api/sim?" + urllib.parse.urlencode(kv))

    def show(seconds):
        end = time.time() + seconds
        while time.time() < end:
            s = get("/api/status")
            print(f"    flying={s['flying']!s:5} t={s['flightTime']:4} s  agl={s['agl'] / 0.3048:6.1f} ft  "
                  f"climb={s['vario']:+.2f} m/s")
            time.sleep(2)

    def phase(title, expect, seconds, **kv):
        print(f"\n== {title}\n   WATCH SHOULD: {expect}")
        if kv:
            sim(**kv)
        show(seconds)

    status = get("/api/status")
    if not status.get("test"):
        sys.exit("This is not the test firmware: see the top of this file.")
    if get("/api/settings").get("lzMode") not in (0, None):
        print("Note: the landing zone is not 'take-off', so heights here may be wrong.")

    try:
        sim(off=1, baro="on", alt=GROUND, vz=0, baroOffset=150, gps="silent", reset=1)
        time.sleep(3.5)
        sim(gps="fix", sats=10, hdop=0.9, speed=0, track=90, lat=51.5, lon=0.5, reset=1)
        phase("On the ground", "show about 0 ft, no buzz", 25)
        sim(speed=8)
        time.sleep(5)
        phase("Take off and climb", "show the height rising, no buzz (first 2 minutes)", 40, vz=2, to=GROUND + 60)
        phase("Cruise until 2 minutes have passed", "stay quiet", 90)
        phase("Descend to 30 ft", "no buzz; 'ALERT ARMED' below 50 ft", 30, vz=-3, to=GROUND + 9)
        phase("Level at 30 ft", "no buzz at all (count any)", 20)
        phase("Gentle rise near the ground (0.5 m/s)", "BUZZ within about a second, then once a second", 7,
              vz=0.5, to=GROUND + 12)
        phase("Level again", "stop buzzing", 10)
        phase("Sink", "no buzz", 6, vz=-0.5, to=GROUND + 9)
        phase("Sharp rise (2 m/s)", "BUZZ quickly", 4, vz=2, to=GROUND + 13)
        phase("Climb away above 50 ft", "buzz stops at 50 ft", 15, vz=2, to=GROUND + 40)
        print("\nNow, with the data stopping in flight: switch the watch's Bluetooth off, or walk out of range.")
        print("The watch should give a different (failure) buzz. 20 s...")
        show(20)
    finally:
        sim(off=1, reset=1)
        print("\nSimulation off. Put the release firmware back before flying: pio run -e release -t upload")


if __name__ == "__main__":
    main()
