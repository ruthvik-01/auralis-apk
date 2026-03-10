/**
 * auth.js — Firebase Auth middleware.
 *
 * Extracts the Bearer token from the Authorization header,
 * verifies it with Firebase Admin, and attaches `req.userId` (Firebase UID).
 */
const { auth } = require("./db");

const JWT_SECRET = process.env.JWT_SECRET || "echo_jwt_secret_change_me";

async function authMiddleware(req, res, next) {
  const header = req.headers.authorization;
  if (!header || !header.startsWith("Bearer ")) {
    return res.status(401).json({ error: "Missing or invalid token" });
  }

  const token = header.split(" ")[1];
  try {
    // Try Firebase ID token verification first
    const decoded = await auth.verifyIdToken(token);
    req.userId = decoded.uid;
    next();
  } catch (firebaseErr) {
    // Fall back to legacy JWT verification for backwards compatibility
    try {
      const jwt = require("jsonwebtoken");
      const decoded = jwt.verify(token, JWT_SECRET);
      req.userId = decoded.userId;
      next();
    } catch (jwtErr) {
      return res.status(401).json({ error: "Token expired or invalid" });
    }
  }
}

module.exports = { authMiddleware, JWT_SECRET };
