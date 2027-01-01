#!/usr/bin/env bash
# MedArena Nakama one-shot deploy for Oracle Cloud Always Free VM (Ubuntu).
# Run as: bash deploy-on-vm.sh   (no paid services; Always Free limits only)
set -euo pipefail
REPO="https://github.com/drbasharmohammad-bit/medpro-watani-direct.git"
BRANCH="medarena-prototype"
DIR="$HOME/medarena-server"

if ! command -v docker >/dev/null 2>&1; then
  sudo apt-get update -y
  sudo apt-get install -y docker.io docker-compose-v2 git curl openssl
  sudo systemctl enable --now docker
  sudo usermod -aG docker "$USER" || true
fi

if [ ! -d "$DIR/.git" ]; then
  git clone --depth 1 -b "$BRANCH" "$REPO" "$DIR"
else
  git -C "$DIR" pull --ff-only
fi
cd "$DIR/medarena/server"

# Generate strong secrets once; never printed.
if [ ! -f .env ]; then
  umask 077
  cat > .env <<ENV
POSTGRES_PASSWORD=$(openssl rand -hex 24)
ENV
  SK=$(openssl rand -hex 16)
  sed -i "s/server_key: .*/server_key: \"$SK\"/" local.yml
  sed -i "s/encryption_key: .*/encryption_key: \"$(openssl rand -hex 24)\"/" local.yml
  sed -i "s/refresh_encryption_key: .*/refresh_encryption_key: \"$(openssl rand -hex 24)\"/" local.yml
  sed -i "s/password: .*/password: \"$(openssl rand -hex 16)\"/" local.yml
  echo "$SK" > "$HOME/medarena-server-key.txt"; chmod 600 "$HOME/medarena-server-key.txt"
fi

# Open port 7350 in host firewall (Oracle security list must also allow it).
sudo iptables -I INPUT -p tcp --dport 7350 -j ACCEPT 2>/dev/null || true
sudo netfilter-persistent save 2>/dev/null || true

sudo docker compose --env-file .env up -d
for i in $(seq 1 30); do
  if curl -fsS http://127.0.0.1:7350/healthcheck >/dev/null 2>&1; then
    IP=$(curl -fsS https://api.ipify.org || hostname -I | awk '{print $1}')
    echo "NAKAMA_OK host=$IP port=7350"
    echo "Server key saved in ~/medarena-server-key.txt (give it to Beans via secure route, not chat)."
    exit 0
  fi
  sleep 3
done
echo "NAKAMA_NOT_READY"; sudo docker compose logs --tail=50 nakama; exit 1
