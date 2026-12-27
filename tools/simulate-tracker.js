#!/usr/bin/env node

"use strict";

const DEFAULTS = {
  device: "PET001",
  lat: 14.5995,
  lng: 120.9842,
  interval: 4,
  battery: 90,
  once: false,
  charging: false
};

function usage() {
  console.log(`
PawTrack tracker simulator

Usage:
  node tools/simulate-tracker.js --url <ingest-url> --key <device-api-key> [options]

Options:
  --url <url>          HTTPS ingestLocation URL (or PAWTRACK_INGEST_URL)
  --key <key>          Value of DEVICE_API_KEY (or DEVICE_API_KEY)
  --device <id>        Device ID (default: PET001)
  --lat <number>       Start latitude (default: ${DEFAULTS.lat})
  --lng <number>       Start longitude (default: ${DEFAULTS.lng})
  --interval <seconds> Send interval (default: ${DEFAULTS.interval})
  --battery <percent>  Starting battery (default: ${DEFAULTS.battery})
  --charging <true|false>
  --once               Send one update and exit
`);
}

function parseArgs(argv) {
  const result = { ...DEFAULTS };
  for (let index = 0; index < argv.length; index += 1) {
    const arg = argv[index];
    const next = argv[index + 1];
    switch (arg) {
      case "--url":
        result.url = next;
        index += 1;
        break;
      case "--key":
        result.key = next;
        index += 1;
        break;
      case "--device":
        result.device = next;
        index += 1;
        break;
      case "--lat":
        result.lat = Number(next);
        index += 1;
        break;
      case "--lng":
        result.lng = Number(next);
        index += 1;
        break;
      case "--interval":
        result.interval = Number(next);
        index += 1;
        break;
      case "--battery":
        result.battery = Number(next);
        index += 1;
        break;
      case "--charging":
        result.charging = next === "true";
        index += 1;
        break;
      case "--once":
        result.once = true;
        break;
      case "--help":
      case "-h":
        usage();
        process.exit(0);
        break;
      default:
        console.error(`Unknown option: ${arg}`);
        usage();
        process.exit(1);
    }
  }
  return result;
}

function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value));
}

function movement(step, centerLat, centerLng) {
  const distance = 40 + 120 * Math.abs(Math.sin(step / 8));
  const bearing = step * 0.35;
  const north = distance * Math.cos(bearing);
  const east = distance * Math.sin(bearing);
  const lat = centerLat + north / 111320;
  const lng = centerLng + east / (111320 * Math.cos(centerLat * Math.PI / 180));
  return { lat, lng };
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  args.url = args.url || process.env.PAWTRACK_INGEST_URL;
  args.key = args.key || process.env.DEVICE_API_KEY;
  args.device = args.device || process.env.PAWTRACK_DEVICE_ID || DEFAULTS.device;

  if (!args.url || !args.key) {
    usage();
    console.error("Both --url and --key are required.");
    process.exit(1);
  }

  try {
    new URL(args.url);
  } catch (error) {
    console.error(`Invalid URL: ${args.url}`);
    process.exit(1);
  }

  if (!Number.isFinite(args.lat) || !Number.isFinite(args.lng)) {
    console.error("Latitude and longitude must be numbers.");
    process.exit(1);
  }
  if (!Number.isFinite(args.interval) || args.interval < 1) {
    console.error("Interval must be at least 1 second.");
    process.exit(1);
  }
  if (!Number.isFinite(args.battery)) {
    console.error("Battery must be a number.");
    process.exit(1);
  }

  let battery = clamp(args.battery, 0, 100);
  let charging = args.charging;
  let step = 0;
  let stopped = false;

  process.on("SIGINT", () => {
    stopped = true;
    console.log("\nStopped.");
    process.exit(0);
  });

  console.log(`Sending ${args.device} updates to ${args.url}`);
  console.log(`Start position: ${args.lat}, ${args.lng}`);
  console.log(`Battery: ${battery.toFixed(0)}%  Interval: ${args.interval}s`);

  while (!stopped) {
    const position = movement(step, args.lat, args.lng);
    const payload = {
      deviceId: args.device,
      lat: Number(position.lat.toFixed(7)),
      lng: Number(position.lng.toFixed(7)),
      speed: Number((0.4 + Math.random() * 2.0).toFixed(2)),
      battery: Math.round(battery),
      signal: 12 + Math.floor(Math.random() * 17),
      satellites: 6 + Math.floor(Math.random() * 9),
      charging,
      timestamp: Math.floor(Date.now() / 1000)
    };

    try {
      const response = await fetch(args.url, {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-api-key": args.key
        },
        body: JSON.stringify(payload)
      });
      const text = await response.text();
      const stamp = new Date().toISOString().slice(11, 19);
      if (response.ok) {
        console.log(`${stamp}  lat=${payload.lat.toFixed(6)} lng=${payload.lng.toFixed(6)} battery=${payload.battery}% charging=${payload.charging}`);
      } else {
        console.error(`${stamp}  HTTP ${response.status}: ${text}`);
      }
    } catch (error) {
      console.error(`Request failed: ${error.message}`);
    }

    step += 1;

    if (charging) {
      battery = Math.min(100, battery + 2);
      if (battery >= 100) {
        charging = false;
      }
    } else {
      battery = Math.max(0, battery - 0.15);
      if (battery <= 20) {
        charging = true;
      }
    }

    if (args.once) {
      break;
    }
    await sleep(args.interval * 1000);
  }
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
