import crypto from "node:crypto";
import express, { Request, Response, NextFunction } from "express";
import cors from "cors";
import helmet from "helmet";
import { Pool } from "pg";
import admin from "firebase-admin";

const PORT = Number(process.env.PORT || 8443);
const DATABASE_URL = process.env.DATABASE_URL || "";
const ENCRYPTION_KEY_HEX = process.env.SECRETS_ENCRYPTION_KEY || "";
const VIDEO_PROVIDER_NAME = process.env.VIDEO_PROVIDER_NAME || "";
const VIDEO_PROVIDER_API_URL = process.env.VIDEO_PROVIDER_API_URL || "";
const VIDEO_PROVIDER_API_KEY = process.env.VIDEO_PROVIDER_API_KEY || "";
const VIDEO_PROVIDER_SUPPORTS_4K = process.env.VIDEO_PROVIDER_SUPPORTS_4K === "true";
const META_GRAPH_VERSION = process.env.META_GRAPH_API_VERSION || "v21.0";

if (admin.apps.length === 0) {
  admin.initializeApp({
    projectId: process.env.FIREBASE_PROJECT_ID || undefined,
  });
}

const pool = DATABASE_URL
  ? new Pool({
      connectionString: DATABASE_URL,
      ssl: process.env.NODE_ENV === "production" ? { rejectUnauthorized: true } : false,
    })
  : null;

interface AuthedRequest extends Request {
  uid?: string;
}

async function authenticateFirebaseToken(
  req: AuthedRequest,
  res: Response,
  next: NextFunction
): Promise<void> {
  const header = req.headers.authorization || "";
  if (!header.startsWith("Bearer ")) {
    res.status(401).json({ error: "Missing Bearer token" });
    return;
  }
  const token = header.slice("Bearer ".length).trim();
  try {
    const decoded = await admin.auth().verifyIdToken(token);
    req.uid = decoded.uid;
    next();
  } catch {
    res.status(401).json({ error: "Invalid or expired session token" });
  }
}

export function encryptSecret(plaintext: string): { ivHex: string; tagHex: string; cipherHex: string } {
  if (!/^[0-9a-fA-F]{64}$/.test(ENCRYPTION_KEY_HEX)) {
    throw new Error("SECRETS_ENCRYPTION_KEY must be a 32-byte (64 hex chars) key.");
  }
  const key = Buffer.from(ENCRYPTION_KEY_HEX, "hex");
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(plaintext, "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();
  return {
    ivHex: iv.toString("hex"),
    tagHex: tag.toString("hex"),
    cipherHex: encrypted.toString("hex"),
  };
}

export function decryptSecret(ivHex: string, tagHex: string, cipherHex: string): string {
  const key = Buffer.from(ENCRYPTION_KEY_HEX, "hex");
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, Buffer.from(ivHex, "hex"));
  decipher.setAuthTag(Buffer.from(tagHex, "hex"));
  const decrypted = Buffer.concat([
    decipher.update(Buffer.from(cipherHex, "hex")),
    decipher.final(),
  ]);
  return decrypted.toString("utf8");
}

const app = express();
app.use(helmet());
app.use(express.json({ limit: "1mb" }));

const allowedOrigins = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

app.use(
  cors({
    origin: allowedOrigins.length > 0 ? allowedOrigins : false,
    methods: ["GET", "POST", "DELETE"],
  })
);

app.get("/health", async (_req: Request, res: Response) => {
  let postgresConnected = false;
  if (pool) {
    try {
      await pool.query("SELECT 1");
      postgresConnected = true;
    } catch {
      postgresConnected = false;
    }
  }
  const videoConfigured = Boolean(VIDEO_PROVIDER_API_URL && VIDEO_PROVIDER_API_KEY);
  res.json({
    status: "ok",
    postgresConnected,
    videoProviderName: VIDEO_PROVIDER_NAME,
    videoProviderConfigured: videoConfigured,
    supports4k: videoConfigured && VIDEO_PROVIDER_SUPPORTS_4K,
    instagramApiConfigured: Boolean(process.env.META_APP_ID && process.env.META_APP_SECRET),
  });
});

app.post("/api/v1/video/render", authenticateFirebaseToken, async (req: AuthedRequest, res: Response) => {
  const uid = req.uid!;
  const { jobId, prompt, hindiScript, scenesSummary, audioCue, aspectRatio, durationSec, resolution } =
    req.body || {};

  if (!jobId || !prompt || aspectRatio !== "9:16" || ![7, 15, 30, 60].includes(Number(durationSec))) {
    res.status(400).json({ error: "Invalid 9:16 video job payload." });
    return;
  }

  if (resolution === "4K" && !VIDEO_PROVIDER_SUPPORTS_4K) {
    res.status(400).json({ error: "4K resolution is not supported by the configured video provider." });
    return;
  }

  if (!VIDEO_PROVIDER_API_URL || !VIDEO_PROVIDER_API_KEY) {
    res.status(503).json({
      jobId,
      status: "PROVIDER_UNAVAILABLE",
      videoUrl: "",
      errorMessage: "No external video-generation provider configured on server.",
    });
    return;
  }

  try {
    const providerUrl = new URL(VIDEO_PROVIDER_API_URL);
    if (providerUrl.protocol !== "https:") {
      throw new Error("Video provider endpoint must use HTTPS.");
    }

    const upstream = await fetch(providerUrl.toString(), {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${VIDEO_PROVIDER_API_KEY}`,
      },
      body: JSON.stringify({
        jobId,
        prompt,
        hindiScript,
        scenesSummary,
        audioCue,
        aspectRatio: "9:16",
        durationSec: Number(durationSec),
        resolution,
      }),
    });

    if (!upstream.ok) {
      const errBody = await upstream.text();
      res.status(502).json({
        jobId,
        status: "FAILED",
        videoUrl: "",
        errorMessage: `Provider HTTP ${upstream.status}: ${errBody.slice(0, 300)}`,
      });
      return;
    }

    const data = (await upstream.json()) as { id?: string; status?: string; videoUrl?: string };
    if (pool) {
      await pool.query(
        `INSERT INTO users (uid, display_name) VALUES ($1, $2) ON CONFLICT (uid) DO NOTHING`,
        [uid, "AITrendPilot User"]
      );
      await pool.query(
        `INSERT INTO video_jobs (job_id, uid, prompt, aspect_ratio, duration_sec, resolution, hindi_script, scenes_summary, audio_cue, provider_job_id, status, video_url)
         VALUES ($1,$2,$3,'9:16',$4,$5,$6,$7,$8,$9,$10,$11)
         ON CONFLICT (job_id) DO UPDATE SET status = EXCLUDED.status, video_url = EXCLUDED.video_url, updated_at = NOW()`,
        [
          jobId,
          uid,
          prompt,
          Number(durationSec),
          resolution,
          hindiScript || "",
          scenesSummary || "",
          audioCue || "",
          data.id || jobId,
          data.status || "DISPATCHED",
          data.videoUrl || "",
        ]
      );
      await pool.query(
        `INSERT INTO audit_logs (uid, action, team, detail) VALUES ($1, $2, $3, $4)`,
        [uid, "VIDEO_RENDER_DISPATCHED", "AI Video Team", `jobId=${jobId}`]
      );
    }

    res.json({
      jobId,
      status: data.status || "DISPATCHED",
      videoUrl: data.videoUrl || "",
      errorMessage: "",
    });
  } catch (err) {
    res.status(500).json({
      jobId,
      status: "FAILED",
      videoUrl: "",
      errorMessage: err instanceof Error ? err.message : "Render dispatch failed",
    });
  }
});

app.get("/api/v1/video/jobs/:jobId", authenticateFirebaseToken, async (req: AuthedRequest, res: Response) => {
  const uid = req.uid!;
  const { jobId } = req.params;
  if (!pool) {
    res.status(503).json({ error: "PostgreSQL not configured" });
    return;
  }
  const result = await pool.query(
    `SELECT job_id, status, video_url, error_message FROM video_jobs WHERE job_id = $1 AND uid = $2`,
    [jobId, uid]
  );
  if (result.rows.length === 0) {
    res.status(404).json({ error: "Job not found" });
    return;
  }
  const row = result.rows[0];
  res.json({
    jobId: row.job_id,
    status: row.status,
    videoUrl: row.video_url || "",
    errorMessage: row.error_message || "",
  });
});

app.get("/api/v1/instagram/status", authenticateFirebaseToken, async (req: AuthedRequest, res: Response) => {
  const uid = req.uid!;
  if (!pool) {
    res.json({
      connected: false,
      handle: "",
      message: "PostgreSQL and Meta Graph API OAuth credentials are not configured on server.",
    });
    return;
  }
  const secretRow = await pool.query(
    `SELECT iv_hex, auth_tag_hex, ciphertext_hex FROM encrypted_user_secrets WHERE uid = $1 AND provider = 'instagram'`,
    [uid]
  );
  if (secretRow.rows.length === 0) {
    res.json({
      connected: false,
      handle: "",
      message: "No Instagram Business/Creator OAuth token linked for this user.",
    });
    return;
  }

  try {
    const token = decryptSecret(
      secretRow.rows[0].iv_hex,
      secretRow.rows[0].auth_tag_hex,
      secretRow.rows[0].ciphertext_hex
    );
    const userRow = await pool.query(`SELECT instagram_ig_user_id, instagram_handle FROM users WHERE uid = $1`, [uid]);
    const igUserId = userRow.rows[0]?.instagram_ig_user_id;
    if (!igUserId) {
      res.json({ connected: false, handle: "", message: "Missing Instagram Business account ID." });
      return;
    }
    const graphResp = await fetch(
      `https://graph.facebook.com/${META_GRAPH_VERSION}/${encodeURIComponent(igUserId)}?fields=username,followers_count&access_token=${encodeURIComponent(token)}`
    );
    if (!graphResp.ok) {
      res.json({ connected: false, handle: "", message: `Meta Graph API returned HTTP ${graphResp.status}` });
      return;
    }
    const profile = (await graphResp.json()) as { username?: string; followers_count?: number };
    res.json({
      connected: true,
      handle: `@${profile.username || userRow.rows[0]?.instagram_handle || ""}`,
      followersCount: profile.followers_count ?? null,
      message: "Connected via official Meta Graph API",
    });
  } catch (err) {
    res.status(500).json({
      connected: false,
      handle: "",
      message: err instanceof Error ? err.message : "Failed to verify Instagram connection",
    });
  }
});

app.post("/api/v1/instagram/publish", authenticateFirebaseToken, async (req: AuthedRequest, res: Response) => {
  const uid = req.uid!;
  const { caption, hashtags, videoUrl } = req.body || {};
  if (!pool) {
    res.status(503).json({ published: false, mediaId: "", message: "Backend PostgreSQL not configured." });
    return;
  }
  const secretRow = await pool.query(
    `SELECT iv_hex, auth_tag_hex, ciphertext_hex FROM encrypted_user_secrets WHERE uid = $1 AND provider = 'instagram'`,
    [uid]
  );
  const userRow = await pool.query(`SELECT instagram_ig_user_id FROM users WHERE uid = $1`, [uid]);
  const igUserId = userRow.rows[0]?.instagram_ig_user_id;
  if (secretRow.rows.length === 0 || !igUserId) {
    res.status(400).json({
      published: false,
      mediaId: "",
      message: "Instagram Graph API OAuth account is not linked.",
    });
    return;
  }
  if (!videoUrl) {
    res.status(400).json({
      published: false,
      mediaId: "",
      message: "Official Meta Graph API Reel publishing requires a rendered HTTPS videoUrl.",
    });
    return;
  }
  const token = decryptSecret(
    secretRow.rows[0].iv_hex,
    secretRow.rows[0].auth_tag_hex,
    secretRow.rows[0].ciphertext_hex
  );
  const containerResp = await fetch(
    `https://graph.facebook.com/${META_GRAPH_VERSION}/${encodeURIComponent(igUserId)}/media`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        media_type: "REELS",
        video_url: videoUrl,
        caption: `${caption || ""}\n\n${hashtags || ""}`.trim(),
        access_token: token,
      }),
    }
  );
  const containerData = (await containerResp.json()) as { id?: string; error?: { message?: string } };
  if (!containerResp.ok || !containerData.id) {
    res.status(502).json({
      published: false,
      mediaId: "",
      message: containerData.error?.message || "Meta Graph container creation failed.",
    });
    return;
  }
  const publishResp = await fetch(
    `https://graph.facebook.com/${META_GRAPH_VERSION}/${encodeURIComponent(igUserId)}/media_publish`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ creation_id: containerData.id, access_token: token }),
    }
  );
  const publishData = (await publishResp.json()) as { id?: string; error?: { message?: string } };
  if (!publishResp.ok || !publishData.id) {
    res.status(502).json({
      published: false,
      mediaId: "",
      message: publishData.error?.message || "Meta Graph media_publish failed.",
    });
    return;
  }
  await pool.query(
    `INSERT INTO audit_logs (uid, action, team, detail) VALUES ($1, $2, $3, $4)`,
    [uid, "INSTAGRAM_PUBLISHED", "Instagram Team", `mediaId=${publishData.id}`]
  );
  res.json({ published: true, mediaId: publishData.id, message: "Published via Official Meta Graph API." });
});

app.listen(PORT, () => {
  console.log(`AITrendPilot HTTPS API server listening on port ${PORT}`);
});
