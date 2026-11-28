#!/usr/bin/env python3
"""Checks the vario's watch service over Bluetooth, without a watch. Runs on the Mac or a PC with Bluetooth.

    pip install bleak
    python3 Tools/ble_check.py                 # 30 s: packets, rate, values, climb noise
    python3 Tools/ble_check.py --seconds 300   # longer climb-noise measurement
    python3 Tools/ble_check.py --audio         # also switches the vario audio off and back
    python3 Tools/ble_check.py --selftest      # no Bluetooth needed

Leave the vario still while it runs: any climb it reports then is noise.
"""
import argparse
import asyncio
import struct
import sys
import time

ADVERTISED = "6e400001-b5a3-f393-e0a9-e50e24dcca9e"
DATA = "7a1e0002-5d3b-4c8e-9f21-6b0a2d9c4e10"
COMMAND = "7a1e0003-5d3b-4c8e-9f21-6b0a2d9c4e10"
FLAGS = ("baro", "agl", "flying", "wind", "speed")
GOLDEN = bytes.fromhex("011f0755e7ff7d0058020e012602d2045a000200")


def decode(b):
    if len(b) != 20 or b[0] != 1:
        raise ValueError(f"not a version 1 packet: {bytes(b).hex()}")
    v = struct.unpack("<BBBBhhHHHHHBB", bytes(b))
    return dict(flags=[n for i, n in enumerate(FLAGS) if v[1] >> i & 1], seq=v[2], battery=v[3], agl=v[4] / 10,
                climb=v[5] / 100, flight_s=v[6], wind_from=v[7], wind_ms=v[8] / 100, speed_ms=v[9] / 100,
                track=v[10], mode=v[11])


def selftest():
    d = decode(GOLDEN)
    assert d == dict(flags=list(FLAGS), seq=7, battery=85, agl=-2.5, climb=1.25, flight_s=600, wind_from=270,
                     wind_ms=5.5, speed_ms=12.34, track=90, mode=2), d
    print("selftest passed")


async def run(args):
    from bleak import BleakClient, BleakScanner

    print("Searching for the vario...")
    dev = await BleakScanner.find_device_by_filter(lambda d, a: ADVERTISED in [u.lower() for u in a.service_uuids],
                                                   timeout=20)
    if not dev:
        sys.exit("FAIL: no vario found (on? are both Bluetooth places taken?)")
    got = []
    async with BleakClient(dev) as c:
        print("Connected to", dev.name)
        if not c.services.get_characteristic(DATA):
            sys.exit("FAIL: no watch service: update the vario to v1.20.0, then turn this computer's Bluetooth off and on")
        await c.start_notify(DATA, lambda _, b: got.append((time.monotonic(), decode(b))))
        last_print = 0
        end = time.monotonic() + args.seconds
        while time.monotonic() < end:
            await asyncio.sleep(0.5)
            if got and time.monotonic() - last_print > 5:
                last_print = time.monotonic()
                print(" ", got[-1][1])
        if args.audio and got:
            before = got[-1][1]["mode"]
            other = 0 if before else 1
            for mode in (other, before):
                await c.write_gatt_char(COMMAND, bytes([1, mode]), response=True)
                await asyncio.sleep(2)
                ok = got[-1][1]["mode"] == mode
                print("PASS" if ok else "FAIL", "vario audio mode set to", mode)

    if len(got) < 2:
        sys.exit("FAIL: no packets received")
    gaps = [b[0] - a[0] for a, b in zip(got, got[1:])]
    lost = sum((b[1]["seq"] - a[1]["seq"] - 1) % 256 for a, b in zip(got, got[1:]))
    climbs = [p["climb"] for _, p in got]
    rate = (len(got) - 1) / (got[-1][0] - got[0][0])
    print(f"\n{len(got)} packets, {rate:.1f} a second, longest gap {max(gaps):.2f} s, {lost} missing")
    print("PASS" if rate >= 3 else "FAIL", "rate at least 3 a second")
    print("PASS" if max(gaps) < 1.5 else "FAIL", "no gap of 1.5 s or more")
    print(f"Climb while still: {min(climbs):+.2f} to {max(climbs):+.2f} m/s")
    for th in (0.2, 0.3, 0.4, 0.5):
        pairs = sum(1 for a, b in zip(climbs, climbs[1:]) if a >= th and b >= th)
        print(f"  trigger {th} m/s: {pairs} pairs of readings would have counted as a climb")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--seconds", type=int, default=30)
    ap.add_argument("--audio", action="store_true")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    selftest() if a.selftest else asyncio.run(run(a))
