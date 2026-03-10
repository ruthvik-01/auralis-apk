/**
 * index.js — Auralis Backend API entry point.
 *
 * Endpoints:
 *   POST /login         — authenticate user
 *   POST /register      — create a new account
 *   POST /track-play    — record song playback
 *   GET  /user/stats    — Sound Capsule analytics
 *   GET  /user/streams  — per-user song streaming history
 */
require("dotenv").config();
const express = require("express");
const cors = require("cors");
const routes = require("./routes");

const app = express();
const PORT = parseInt(process.env.PORT || "3000", 10);

app.use(cors());
app.use(express.json());

// Health check
app.get("/", (_req, res) => {
  res.json({ status: "Auralis API is running" });
});

// API routes
app.use(routes);

app.listen(PORT, () => {
  console.log(`✔ Auralis API server listening on http://localhost:${PORT}`);
});
