// Video Studio 3.35 free cloud: the "key opener".
// The phone encrypts each job with a fresh AES key and wraps that key with this server's RSA public key (in the app).
// Only the owner's GitHub Actions worker (proved with GitHub's signed OIDC token, checked here) can have keys unwrapped.
// The private key lives only in this project's environment variable VS_PRIV; nothing is stored or logged.
const crypto = require("crypto");

const ISS = "https://token.actions.githubusercontent.com";
const AUD = "videostudio-cloud";
const REPO = "Josim-999/NMSD.A";
const WORKFLOW = REPO + "/.github/workflows/cloud-worker.yml@";
let jwks = null, jwksAt = 0;

function b64url(s) { return Buffer.from(s.replace(/-/g, "+").replace(/_/g, "/"), "base64"); }

async function keyFor(kid) {
  if (!jwks || Date.now() - jwksAt > 3600e3 || !jwks.keys.some(k => k.kid === kid)) {
    const r = await fetch(ISS + "/.well-known/jwks");
    jwks = await r.json(); jwksAt = Date.now();
  }
  const jwk = jwks.keys.find(k => k.kid === kid);
  if (!jwk) throw new Error("unknown key");
  return crypto.createPublicKey({ key: jwk, format: "jwk" });
}

async function verify(token) {
  const [h, p, s] = String(token || "").split(".");
  if (!s) throw new Error("no token");
  const head = JSON.parse(b64url(h).toString());
  if (head.alg !== "RS256") throw new Error("bad alg");
  const ok = crypto.verify("RSA-SHA256", Buffer.from(h + "." + p), await keyFor(head.kid), b64url(s));
  if (!ok) throw new Error("bad signature");
  const c = JSON.parse(b64url(p).toString());
  const now = Date.now() / 1000;
  if (c.iss !== ISS || c.aud !== AUD || !(c.exp > now) || !(c.nbf === undefined || c.nbf <= now + 60)) throw new Error("bad claims");
  if (c.repository !== REPO || !String(c.job_workflow_ref || "").startsWith(WORKFLOW)) throw new Error("not the owner's worker");
  if (!["workflow_dispatch", "push"].includes(c.event_name)) throw new Error("bad event");
  return c;
}

module.exports = async (req, res) => {
  if (req.method === "GET") { res.status(200).json({ ok: true, service: "videostudio-key" }); return; }
  if (req.method !== "POST") { res.status(405).end(); return; }
  try {
    const body = typeof req.body === "string" ? JSON.parse(req.body) : (req.body || {});
    await verify(body.token);
    const priv = (process.env.VS_PRIV || "").replace(/\\n/g, "\n");
    const keys = (body.wrapped || []).slice(0, 50).map(w => {
      try {
        return crypto.privateDecrypt({ key: priv, padding: crypto.constants.RSA_PKCS1_OAEP_PADDING, oaepHash: "sha256" },
          Buffer.from(w, "base64")).toString("base64");
      } catch (e) { return null; }
    });
    res.status(200).json({ keys });
  } catch (e) {
    res.status(403).json({ error: String(e.message || e).slice(0, 80) });
  }
};
