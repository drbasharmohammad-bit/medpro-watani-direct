# MedArena

Medical action games for every medical student. English primary, full Arabic.
Independent identity — no relation to Med Pro.

Flagship: **BODY ROYALE** — battle royale inside the human body: drop into an
organ arena, loot antibodies and medical tools, infection zone shrinks,
medical questions open power crates, last doctor standing wins.
Supporting mode in prototype 1: **Cell Defender** co-op waves.

Every game shows OFFLINE / ONLINE per its nature. Offline is fully playable
with no connection; online is multiplayer on a free self-hosted Nakama server.

## Run / build
- Godot 4.8, Mobile renderer, Android export via GitHub Actions (`.github/workflows/build.yml`).
- Font and icon are stored base64-encoded and decoded in CI.
- All 3D art in prototype 1 is generated in code (`main.gd`); no external
  asset packs, so no third-party asset licences inside the game.
- Thmanyah font (owner's font files) for Arabic. Godot MIT, Nakama Apache-2.0.

## Free online server (Nakama)
`server/docker-compose.yml` runs Nakama + PostgreSQL. Deploy on Oracle Cloud
Always Free (or any free VM): install Docker, copy `server/`, change every key
in `server/local.yml` and `POSTGRES_PASSWORD`, `docker compose up -d`, open
port 7350, then set `host` in `server_config.cfg` and rebuild.
Oracle Always Free may require card verification at signup (no charge if you
stay within Always Free limits). Limits: one small VM = hundreds of concurrent
players for this prototype, not unlimited; TLS needs a domain + reverse proxy.
CI proves multiplayer with two real clients (`tools/smoke_nakama.py`):
device auth -> matchmaker -> authoritative match -> shared state.
