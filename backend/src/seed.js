/**
 * seed.js — Create test user and sample stream data in Firebase.
 *
 * Run:  npm run seed
 * Credentials:  test@auralis.com / password123
 */
require("dotenv").config();
const { db, auth, admin } = require("./db");

async function seed() {
  const email = "test@auralis.com";
  const password = "password123";

  try {
    // Create or get test user in Firebase Auth
    let userRecord;
    try {
      userRecord = await auth.getUserByEmail(email);
      console.log(`✔ User already exists: ${email} (uid=${userRecord.uid})`);
    } catch (err) {
      if (err.code === "auth/user-not-found") {
        userRecord = await auth.createUser({ email, password });
        console.log(`✔ Created user: ${email} / ${password}  (uid=${userRecord.uid})`);
      } else {
        throw err;
      }
    }

    const userId = userRecord.uid;

    // Insert sample stream data
    const samplePlays = [
      { song_id: "saavn_001", song_title: "Blinding Lights",    artist: "The Weeknd",    duration: 30 },
      { song_id: "saavn_002", song_title: "Levitating",         artist: "Dua Lipa",      duration: 30 },
      { song_id: "saavn_003", song_title: "Stay",               artist: "The Kid LAROI", duration: 30 },
      { song_id: "saavn_001", song_title: "Blinding Lights",    artist: "The Weeknd",    duration: 30 },
      { song_id: "saavn_004", song_title: "Peaches",            artist: "Justin Bieber", duration: 30 },
      { song_id: "saavn_001", song_title: "Blinding Lights",    artist: "The Weeknd",    duration: 30 },
      { song_id: "saavn_002", song_title: "Levitating",         artist: "Dua Lipa",      duration: 30 },
      { song_id: "saavn_005", song_title: "Vaaste",             artist: "Dhvani Bhanushali", duration: 30 },
    ];

    for (const play of samplePlays) {
      // Push to listening_history
      await db.ref(`listening_history/${userId}`).push().set({
        song_id: play.song_id,
        song_title: play.song_title,
        artist: play.artist,
        duration: play.duration,
        created_at: admin.database.ServerValue.TIMESTAMP,
      });

      // Upsert song_stats
      const statRef = db.ref(`song_stats/${userId}/${play.song_id}`);
      const snap = await statRef.get();
      if (snap.exists()) {
        await statRef.update({
          play_count: (snap.val().play_count || 0) + 1,
          updated_at: admin.database.ServerValue.TIMESTAMP,
        });
      } else {
        await statRef.set({
          song_id: play.song_id,
          song_title: play.song_title,
          artist: play.artist,
          image_url: "",
          play_count: 1,
          updated_at: admin.database.ServerValue.TIMESTAMP,
        });
      }
    }
    console.log(`✔ Seeded ${samplePlays.length} sample plays for user ${userId}`);

    // Show stream history
    const historySnap = await db.ref(`listening_history/${userId}`).orderByChild("created_at").get();
    console.log(`\n   User ${email} stream history:`);
    let i = 1;
    historySnap.forEach((child) => {
      const r = child.val();
      console.log(`   ${i}. "${r.song_title}" by ${r.artist} — ${new Date(r.created_at).toISOString()}`);
      i++;
    });

  } catch (err) {
    console.error("✘ Seed failed:", err.message);
    process.exit(1);
  } finally {
    process.exit(0);
  }
}

seed();
