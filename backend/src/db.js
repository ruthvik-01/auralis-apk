require("dotenv").config();
const admin = require("firebase-admin");

// Initialize Firebase Admin SDK.
// Expects FIREBASE_SERVICE_ACCOUNT_PATH env var pointing to the service account JSON,
// or FIREBASE_SERVICE_ACCOUNT containing the JSON string directly.
// Falls back to Application Default Credentials (e.g. on Cloud Run / GCE).
const databaseURL =
  process.env.FIREBASE_DATABASE_URL ||
  "https://auralis-dfd64-default-rtdb.firebaseio.com";

if (!admin.apps.length) {
  const options = { databaseURL };

  if (process.env.FIREBASE_SERVICE_ACCOUNT_PATH) {
    const serviceAccount = require(process.env.FIREBASE_SERVICE_ACCOUNT_PATH);
    options.credential = admin.credential.cert(serviceAccount);
  } else if (process.env.FIREBASE_SERVICE_ACCOUNT) {
    const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
    options.credential = admin.credential.cert(serviceAccount);
  }
  // else: uses Application Default Credentials

  admin.initializeApp(options);
}

const db = admin.database();
const auth = admin.auth();

module.exports = { admin, db, auth };
