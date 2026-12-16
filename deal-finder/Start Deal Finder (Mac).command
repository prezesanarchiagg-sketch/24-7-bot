#!/bin/bash
cd "$(dirname "$0")"
if ! command -v node >/dev/null 2>&1; then
  echo "Node.js is not installed. Download it from https://nodejs.org and run this file again."
  open https://nodejs.org
  read -n 1 -s -r -p "Press any key to close"
  exit 1
fi
node app.js
