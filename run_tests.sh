#!/bin/sh
# Logic tests on a Mac (needs only Xcode's swiftc).
set -e
cd "$(dirname "$0")"
out="${TMPDIR:-/tmp}/parawatch-tests"
swiftc Sources/WatchPacket.swift Sources/ClimbAlert.swift Sources/DemoFlight.swift Sources/RelativeWind.swift Tests/main.swift -o "$out"
"$out"
