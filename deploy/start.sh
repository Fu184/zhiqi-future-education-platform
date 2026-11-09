#!/bin/sh
set -eu
cd "$(dirname "$0")/backend"
test -f .env || { echo 'Configure backend/.env using .env.example first.' >&2; exit 1; }
exec java -jar platform.jar --spring.profiles.active=prod,mysql
