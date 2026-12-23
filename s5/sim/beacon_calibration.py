"""Beacon check and calibration with a laptop (Bluetooth on). Run from s5/:

  python -m sim.beacon_calibration list              show every FLOCK beacon and its signal
  python -m sim.beacon_calibration calibrate 3 8     stand 1 m from beacon major=3 minor=8 for 20 s

Results are saved to buildings/beacon_calibration.json.
"""
import asyncio
import json
import pathlib
import statistics
import struct
import sys

from bleak import BleakScanner

FLOCK_PREFIX = "f10c0000"   # first 8 hex characters of every FLOCK beacon UUID
OUT = pathlib.Path(__file__).resolve().parents[1] / "buildings" / "beacon_calibration.json"


def parse_ibeacon(adv):
    """Return (uuid, major, minor), or None if this is not an iBeacon."""
    data = adv.manufacturer_data.get(0x004C)   # Apple company id, used by iBeacon
    if not data or len(data) < 23 or data[0] != 0x02 or data[1] != 0x15:
        return None
    uuid = data[2:18].hex()
    major, minor = struct.unpack(">HH", data[18:22])
    return uuid, major, minor


async def collect(seconds: float):
    """Listen for some seconds and keep the signal strength of each FLOCK beacon."""
    samples: dict[tuple, list[int]] = {}

    def cb(device, adv):
        ib = parse_ibeacon(adv)
        if ib and ib[0].startswith(FLOCK_PREFIX):
            samples.setdefault(ib, []).append(adv.rssi)

    async with BleakScanner(cb):
        await asyncio.sleep(seconds)
    return samples


def trimmed_mean(xs):
    """Average without the highest and lowest 10 % (removes odd packets)."""
    xs = sorted(xs)
    k = len(xs) // 10
    return statistics.mean(xs[k:len(xs) - k] or xs)


async def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "list"
    if mode == "list":
        s = await collect(10)
        for (uuid, major, minor), r in sorted(s.items()):
            print(f"major={major:<3} minor={minor:<3} rssi={trimmed_mean(r):6.1f} dBm   ({len(r)} packets)")
        if not s:
            print("no FLOCK beacons found - check UUID / power / Bluetooth")
    elif mode == "calibrate":
        major, minor = int(sys.argv[2]), int(sys.argv[3])
        print("stand 1 m from the beacon, hold still for 20 s...")
        s = await collect(20)
        r = [x for (u, ma, mi), xs in s.items() if (ma, mi) == (major, minor) for x in xs]
        if not r:
            print("beacon not seen")
            return
        cal = json.loads(OUT.read_text()) if OUT.exists() else {}
        key = f"{major}-{minor}"
        cal[key] = {"rssi_1m": round(trimmed_mean(r), 1), "packets": len(r)}
        OUT.write_text(json.dumps(cal, indent=2))
        print(f"saved {key}: rssi_1m = {cal[key]['rssi_1m']} dBm")


if __name__ == "__main__":
    asyncio.run(main())
