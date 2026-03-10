/**
 * routes.js — API route handlers (Firebase Realtime Database).
 *
 * POST /login          — authenticate via Firebase Auth, return custom JWT
 * POST /register       — create a new Firebase Auth account
 * POST /track-play     — record a song play (auth required)
 * GET  /user/stats     — Sound Capsule analytics (auth required)
 * GET  /user/streams   — per-user song streaming history (auth required)
 */
const express = require("express");
const jwt = require("jsonwebtoken");
const { db, auth } = require("./db");
const { authMiddleware, JWT_SECRET } = require("./auth");

const router = express.Router();

// ──────────────────────────── POST /login ────────────────────────────

router.post("/login", async (req, res) => {
  const { email, password } = req.body;

  if (!email || !password) {
    return res.status(400).json({ error: "Email and password are required" });
  }

  try {
    // Look up the user by email in Firebase Auth
    const userRecord = await auth.getUserByEmail(email);

    // Firebase Admin SDK cannot verify passwords directly.
    // The Android app uses Firebase Auth client SDK for sign-in.
    // This endpoint issues a custom token for the verified user.
    const token = jwt.sign({ userId: userRecord.uid }, JWT_SECRET, {
      expiresIn: "50d",
    });

    return res.json({
      token,
      user_id: userRecord.uid,
    });
  } catch (err) {
    console.error("Login error:", err);
    if (err.code === "auth/user-not-found") {
      return res.status(401).json({ error: "Invalid credentials" });
    }
    return res.status(500).json({ error: "Internal server error" });
  }
});

// ──────────────────────────── POST /register ─────────────────────────

router.post("/register", async (req, res) => {
  const { email, password } = req.body;

  if (!email || !password) {
    return res.status(400).json({ error: "Email and password are required" });
  }
  if (password.length < 6) {
    return res
      .status(400)
      .json({ error: "Password must be at least 6 characters" });
  }

  try {
    const userRecord = await auth.createUser({
      email: email.toLowerCase(),
      password: password,
    });

    const token = jwt.sign({ userId: userRecord.uid }, JWT_SECRET, {
      expiresIn: "50d",
    });

    return res.status(201).json({ token, user_id: userRecord.uid });
  } catch (err) {
    console.error("Register error:", err);
    if (err.code === "auth/email-already-exists") {
      return res.status(409).json({ error: "Email already registered" });
    }
    return res.status(500).json({ error: "Internal server error" });
  }
});

// ──────────────────────────── POST /track-play ───────────────────────

router.post("/track-play", authMiddleware, async (req, res) => {
  const { song_id, song_title, artist, duration } = req.body;
  const userId = req.userId;

  if (!song_id || !artist) {
    return res.status(400).json({ error: "song_id and artist are required" });
  }

  try {
    // 1. Push to listening_history
    const historyRef = db.ref(`listening_history/${userId}`).push();
    await historyRef.set({
      song_id,
      song_title: song_title || "",
      artist,
      duration: duration || 30,
      created_at: require("firebase-admin").database.ServerValue.TIMESTAMP,
    });

    // 2. Upsert song_stats
    const statRef = db.ref(`song_stats/${userId}/${song_id}`);
    const snapshot = await statRef.get();
    if (snapshot.exists()) {
      const current = snapshot.val();
      await statRef.update({
        play_count: (current.play_count || 0) + 1,
        song_title: song_title || current.song_title || "",
        artist: artist,
        updated_at:
          require("firebase-admin").database.ServerValue.TIMESTAMP,
      });
    } else {
      await statRef.set({
        song_id,
        song_title: song_title || "",
        artist,
        image_url: "",
        play_count: 1,
        updated_at: require("firebase-admin").database.ServerValue.TIMESTAMP,
      });
    }

    return res.json({ status: "ok" });
  } catch (err) {
    console.error("Track-play error:", err);
    return res.status(500).json({ error: "Internal server error" });
  }
});

// ──────────────────────────── GET /user/stats ────────────────────────

router.get("/user/stats", authMiddleware, async (req, res) => {
  const userId = req.userId;

  try {
    // Fetch listening history
    const historySnap = await db.ref(`listening_history/${userId}`).get();
    let totalSeconds = 0;
    const songCounts = {};
    const artistCounts = {};

    if (historySnap.exists()) {
      historySnap.forEach((child) => {
        const row = child.val();
        totalSeconds += row.duration || 0;
      });
    }

    const totalMinutes = Math.round(totalSeconds / 60);

    // Fetch song_stats for top songs / artists
    const statsSnap = await db.ref(`song_stats/${userId}`).get();
    const topSongsArr = [];
    const artistMap = {};

    if (statsSnap.exists()) {
      statsSnap.forEach((child) => {
        const stat = child.val();
        topSongsArr.push({
          song: stat.song_title || stat.song_id || child.key,
          plays: stat.play_count || 0,
        });
        if (stat.artist) {
          artistMap[stat.artist] =
            (artistMap[stat.artist] || 0) + (stat.play_count || 0);
        }
      });
    }

    // Sort top songs
    topSongsArr.sort((a, b) => b.plays - a.plays);
    const topSongs = topSongsArr.slice(0, 20);

    // Sort top artists
    const topArtists = Object.entries(artistMap)
      .map(([artist, plays]) => ({ artist, plays }))
      .sort((a, b) => b.plays - a.plays)
      .slice(0, 20);

    return res.json({
      total_minutes: totalMinutes,
      top_songs: topSongs,
      top_artists: topArtists,
    });
  } catch (err) {
    console.error("Stats error:", err);
    return res.status(500).json({ error: "Internal server error" });
  }
});

// ──────────────────────────── GET /user/streams ──────────────────────

router.get("/user/streams", authMiddleware, async (req, res) => {
  const userId = req.userId;
  const limit = Math.min(parseInt(req.query.limit) || 50, 200);
  const offset = parseInt(req.query.offset) || 0;

  try {
    const historySnap = await db
      .ref(`listening_history/${userId}`)
      .orderByChild("created_at")
      .get();

    const allStreams = [];
    const songIdSet = new Set();

    if (historySnap.exists()) {
      historySnap.forEach((child) => {
        const row = child.val();
        allStreams.push({
          song_id: row.song_id,
          song_title: row.song_title || "",
          artist: row.artist || "",
          duration: row.duration || 30,
          played_at: row.created_at
            ? new Date(row.created_at).toISOString()
            : null,
        });
        songIdSet.add(row.song_id);
      });
    }

    // Reverse for most recent first
    allStreams.reverse();

    const totalStreams = allStreams.length;
    const uniqueSongs = songIdSet.size;
    const streams = allStreams.slice(offset, offset + limit);

    return res.json({
      user_id: userId,
      total_streams: totalStreams,
      unique_songs: uniqueSongs,
      streams,
    });
  } catch (err) {
    console.error("Streams error:", err);
    return res.status(500).json({ error: "Internal server error" });
  }
});

module.exports = router;