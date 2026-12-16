#!/bin/bash
cd "$(dirname "$0")"
command -v node >/dev/null 2>&1 || { echo "Install Node.js from https://nodejs.org first."; exit 1; }
exec node app.js
