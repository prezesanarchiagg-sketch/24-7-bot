#!/bin/bash
# Builds the game page for the website: index.html (local), docs/play.html (website, installable app),
# site/gorilla-hunt.html, docs/version.json, and points the website's play links at the new version.
set -e
cd "$(dirname "$0")"
V=${1:-$(date +%s)}
{ printf '<!doctype html>\n<html lang="en">\n<head>\n<meta charset="utf-8">\n<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no,viewport-fit=cover">\n</head>\n<body>\n'; cat game.html; printf '\n</body>\n</html>\n'; } > index.html
python3 - "$V" <<'PY'
import sys
v=sys.argv[1];s=open('index.html').read();head=open('pwa-head.html').read().rstrip('\n')
s=s.replace('<meta charset="utf-8">','<meta charset="utf-8">\n'+head,1).replace("const BUILD='__BUILD__'",f"const BUILD='{v}'",1)
open('../docs/play.html','w').write(s)
PY
cp index.html site/gorilla-hunt.html
echo "{\"v\":\"$V\"}" > ../docs/version.json
sed -i "s/play.html?v=[0-9]*/play.html?v=$V/g" ../docs/index.html
# web-portal package (itch.io, Game Jolt, Newgrounds...): launcher + bundled copy
mkdir -p ../docs/downloads && cp ../docs/play.html ../web-portals/game.html && (cd ../web-portals && rm -f ../docs/downloads/gorilla-hunt-web.zip && zip -q -X ../docs/downloads/gorilla-hunt-web.zip index.html game.html)
echo "built $V"
