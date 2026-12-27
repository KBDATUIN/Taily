"use strict";

const crypto = require("crypto");
const { initializeApp } = require("firebase-admin/app");
const { getDatabase } = require("firebase-admin/database");
const { getMessaging } = require("firebase-admin/messaging");
const { logger } = require("firebase-functions");
const { onValueWritten } = require("firebase-functions/v2/database");
const { onRequest } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");

initializeApp();

const db = getDatabase();
const LOW_BATTERY_THRESHOLD = 20;
const OFFLINE_AFTER_SECONDS = 5 * 60;

function toNumber(value, fallback = 0) {
  const number = Number(value);
  return Number.isFinite(number) ? number : fallback;
}

function toBoolean(value) {
  return value === true || value === "true" || value === 1 || value === "1";
}

function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value));
}

function validGps(lat, lng) {
  return Number.isFinite(lat)
    && Number.isFinite(lng)
    && !(lat === 0 && lng === 0)
    && lat >= -90
    && lat <= 90
    && lng >= -180
    && lng <= 180;
}

function timestampSeconds(value) {
  const raw = toNumber(value, 0);
  if (raw <= 0) {
    return 0;
  }
  return raw > 1e12 ? Math.floor(raw / 1000) : Math.floor(raw);
}

function alertTimestampMs(payload) {
  const seconds = timestampSeconds(payload && payload.timestamp);
  return seconds > 0 ? seconds * 1000 : Date.now();
}

function distanceMeters(lat1, lng1, lat2, lng2) {
  const earthRadius = 6371000;
  const dLat = (lat2 - lat1) * Math.PI / 180;
  const dLng = (lng2 - lng1) * Math.PI / 180;
  const a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
    + Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180)
    * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

async function getOwners(deviceId) {
  const snapshot = await db.ref(`devices/${deviceId}/owners`).get();
  if (!snapshot.exists()) {
    return [];
  }
  return Object.keys(snapshot.val() || {});
}

async function getPetName(uid, deviceId) {
  const snapshot = await db.ref(`users/${uid}/devices/${deviceId}/name`).get();
  const name = snapshot.val();
  return typeof name === "string" && name.trim() ? name.trim() : deviceId;
}

async function sendPush(uid, alert) {
  const tokenSnapshot = await db.ref(`users/${uid}/fcmToken`).get();
  const token = tokenSnapshot.val();
  if (typeof token !== "string" || token.length === 0) {
    return;
  }

  try {
    await getMessaging().send({
      token,
      data: {
        alertId: String(alert.id || ""),
        type: String(alert.type || ""),
        message: String(alert.message || ""),
        timestamp: String(alert.timestamp || Date.now()),
        lat: String(alert.lat || 0),
        lng: String(alert.lng || 0),
        deviceId: String(alert.deviceId || ""),
        geofenceId: String(alert.geofenceId || "")
      },
      android: {
        priority: "high"
      }
    });
  } catch (error) {
    logger.warn("Could not send FCM alert", {
      uid,
      type: alert.type,
      error: error.message
    });
  }
}

async function createAlert(uid, alert) {
  const reference = db.ref(`users/${uid}/alerts`).push();
  const id = reference.key;
  const record = {
    type: alert.type,
    message: alert.message,
    timestamp: alert.timestamp,
    lat: alert.lat,
    lng: alert.lng,
    deviceId: alert.deviceId,
    geofenceId: alert.geofenceId || ""
  };
  await reference.set(record);
  await sendPush(uid, { ...record, id });
  return id;
}

async function evaluateFences(uid, deviceId, payload, petName, at) {
  const fencesSnapshot = await db.ref(`users/${uid}/geofences`).get();
  if (!fencesSnapshot.exists()) {
    return;
  }

  const stateReference = db.ref(`devices/${deviceId}/status/inside/${uid}`);
  const stateSnapshot = await stateReference.get();
  const previousState = stateSnapshot.val() || {};
  const stateUpdates = {};
  const alerts = [];

  fencesSnapshot.forEach((fenceSnapshot) => {
    const fenceId = fenceSnapshot.key;
    if (!fenceId) {
      return;
    }
    const fence = fenceSnapshot.val() || {};
    const radius = toNumber(fence.radius, 0);

    if (fence.active === false || radius <= 0) {
      if (Object.prototype.hasOwnProperty.call(previousState, fenceId)) {
        stateUpdates[fenceId] = null;
      }
      return;
    }

    const fenceLat = toNumber(fence.lat, 0);
    const fenceLng = toNumber(fence.lng, 0);
    const inside = distanceMeters(payload.lat, payload.lng, fenceLat, fenceLng) <= radius;

    if (!Object.prototype.hasOwnProperty.call(previousState, fenceId)
      || previousState[fenceId] === null) {
      stateUpdates[fenceId] = inside;
      return;
    }

    const wasInside = previousState[fenceId] === true;
    if (wasInside === inside) {
      return;
    }

    stateUpdates[fenceId] = inside;
    const zoneName = typeof fence.name === "string" && fence.name.trim()
      ? fence.name.trim()
      : "zone";

    if (wasInside && fence.notifyOnExit !== false) {
      alerts.push({
        type: "geofence_exit",
        message: `${petName} left ${zoneName}`,
        timestamp: at,
        lat: payload.lat,
        lng: payload.lng,
        deviceId,
        geofenceId: fenceId
      });
    } else if (!wasInside && fence.notifyOnEnter !== false) {
      alerts.push({
        type: "geofence_enter",
        message: `${petName} entered ${zoneName}`,
        timestamp: at,
        lat: payload.lat,
        lng: payload.lng,
        deviceId,
        geofenceId: fenceId
      });
    }
  });

  if (Object.keys(stateUpdates).length > 0) {
    await stateReference.update(stateUpdates);
  }
  for (const alert of alerts) {
    await createAlert(uid, alert);
  }
}

async function evaluateOwnerAlerts(uid, deviceId, before, after) {
  const petName = await getPetName(uid, deviceId);
  const at = alertTimestampMs(after);
  const battery = toNumber(after.battery, 0);
  const charging = toBoolean(after.charging);

  if (before && typeof before === "object") {
    const previousBattery = toNumber(before.battery, 0);
    const previousCharging = toBoolean(before.charging);

    if (previousBattery > 0
      && battery > 0
      && previousBattery >= LOW_BATTERY_THRESHOLD
      && battery < LOW_BATTERY_THRESHOLD) {
      await createAlert(uid, {
        type: "low_battery",
        message: `${petName} battery is low (${battery}%)`,
        timestamp: at,
        lat: toNumber(after.lat, 0),
        lng: toNumber(after.lng, 0),
        deviceId,
        geofenceId: ""
      });
    }

    if (!previousCharging && charging) {
      await createAlert(uid, {
        type: "charging_started",
        message: `${petName} started charging`,
        timestamp: at,
        lat: toNumber(after.lat, 0),
        lng: toNumber(after.lng, 0),
        deviceId,
        geofenceId: ""
      });
    } else if (previousCharging && !charging) {
      await createAlert(uid, {
        type: "charging_stopped",
        message: `${petName} stopped charging`,
        timestamp: at,
        lat: toNumber(after.lat, 0),
        lng: toNumber(after.lng, 0),
        deviceId,
        geofenceId: ""
      });
    }
  }

  const lat = toNumber(after.lat, 0);
  const lng = toNumber(after.lng, 0);
  if (validGps(lat, lng)) {
    await evaluateFences(uid, deviceId, {
      ...after,
      lat,
      lng
    }, petName, at);
  }
}

async function notifyOffline(deviceId, deviceSnapshot) {
  const owners = await getOwners(deviceId);
  if (owners.length === 0) {
    return;
  }

  const at = Date.now();
  const lat = toNumber(deviceSnapshot.child("live/lat").val(), 0);
  const lng = toNumber(deviceSnapshot.child("live/lng").val(), 0);
  const results = await Promise.allSettled(owners.map(async (uid) => {
    const petName = await getPetName(uid, deviceId);
    await createAlert(uid, {
      type: "offline",
      message: `${petName} has been offline for more than 5 minutes`,
      timestamp: at,
      lat,
      lng,
      deviceId,
      geofenceId: ""
    });
  }));

  results.forEach((result) => {
    if (result.status === "rejected") {
      logger.warn("Could not create offline alert", {
        deviceId,
        error: result.reason && result.reason.message
      });
    }
  });

  await db.ref(`devices/${deviceId}/status`).update({
    offlineNotified: true,
    offlineNotifiedAt: at
  });
}

function secureEquals(left, right) {
  const a = Buffer.from(String(left));
  const b = Buffer.from(String(right));
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

exports.onLiveUpdate = onValueWritten("/devices/{deviceId}/live", async (event) => {
  const deviceId = event.params.deviceId;
  const after = event.data.after.val();
  if (!after || typeof after !== "object") {
    return;
  }

  const before = event.data.before.val();
  await db.ref(`devices/${deviceId}/status/offlineNotified`).set(false);

  const owners = await getOwners(deviceId);
  if (owners.length === 0) {
    logger.info("Live update for device without owners", { deviceId });
    return;
  }

  await Promise.all(owners.map(async (uid) => {
    try {
      await evaluateOwnerAlerts(uid, deviceId, before, after);
    } catch (error) {
      logger.error("Could not evaluate alerts for owner", {
        uid,
        deviceId,
        error: error.message
      });
    }
  }));
});

exports.checkOfflineDevices = onSchedule("every 5 minutes", async () => {
  const devicesSnapshot = await db.ref("devices").get();
  if (!devicesSnapshot.exists()) {
    return;
  }

  const nowSeconds = Math.floor(Date.now() / 1000);
  const checks = [];

  devicesSnapshot.forEach((deviceSnapshot) => {
    const deviceId = deviceSnapshot.key;
    if (!deviceId) {
      return;
    }

    const lastSeen = timestampSeconds(deviceSnapshot.child("live/timestamp").val());
    if (lastSeen <= 0 || nowSeconds - lastSeen <= OFFLINE_AFTER_SECONDS) {
      return;
    }
    if (deviceSnapshot.child("status/offlineNotified").val() === true) {
      return;
    }

    checks.push(notifyOffline(deviceId, deviceSnapshot).catch((error) => {
      logger.error("Offline check failed", {
        deviceId,
        error: error.message
      });
    }));
  });

  await Promise.all(checks);
});

exports.ingestLocation = onRequest({ maxInstances: 10 }, async (request, response) => {
  if (request.method !== "POST") {
    response.status(405).json({ error: "Use POST" });
    return;
  }

  const configuredKey = process.env.DEVICE_API_KEY || "";
  if (!configuredKey) {
    response.status(503).json({ error: "DEVICE_API_KEY is not configured" });
    return;
  }

  const suppliedKey = request.get("x-api-key") || "";
  if (!secureEquals(suppliedKey, configuredKey)) {
    response.status(401).json({ error: "Invalid API key" });
    return;
  }

  const body = request.body;
  if (!body || typeof body !== "object") {
    response.status(400).json({ error: "Expected a JSON body" });
    return;
  }

  const deviceId = String(body.deviceId || "").trim();
  if (!/^[A-Za-z0-9_-]{1,64}$/.test(deviceId)) {
    response.status(400).json({ error: "Invalid deviceId" });
    return;
  }

  const lat = Number(body.lat);
  const lng = Number(body.lng);
  if (!Number.isFinite(lat)
    || !Number.isFinite(lng)
    || lat < -90
    || lat > 90
    || lng < -180
    || lng > 180) {
    response.status(400).json({ error: "Invalid coordinates" });
    return;
  }

  const timestamp = timestampSeconds(body.timestamp) || Math.floor(Date.now() / 1000);
  const payload = {
    deviceId,
    lat,
    lng,
    speed: Math.max(0, toNumber(body.speed, 0)),
    battery: clamp(Math.round(toNumber(body.battery, 0)), 0, 100),
    signal: clamp(Math.round(toNumber(body.signal, 0)), 0, 31),
    satellites: Math.max(0, Math.round(toNumber(body.satellites, 0))),
    charging: toBoolean(body.charging),
    timestamp
  };

  const updates = {
    [`devices/${deviceId}/live`]: payload,
    [`devices/${deviceId}/status/offlineNotified`]: false
  };

  if (validGps(lat, lng)) {
    updates[`devices/${deviceId}/history/${timestamp}`] = payload;
  }

  const firmware = body.firmware;
  if (typeof firmware === "string" && firmware.trim()) {
    updates[`devices/${deviceId}/info/firmware`] = firmware.trim().slice(0, 120);
  }

  try {
    await db.ref().update(updates);
    response.status(200).json({
      ok: true,
      deviceId,
      timestamp
    });
  } catch (error) {
    logger.error("Could not store ingested location", {
      deviceId,
      error: error.message
    });
    response.status(500).json({ error: "Could not store location" });
  }
});

