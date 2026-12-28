#!/usr/bin/env bash
# Everything that can be checked without a phone, in a few seconds. The same runs on GitHub for every pull request.
set -uo pipefail; cd "$(dirname "$0")/.."; bad=0; say(){ if [ "$1" = 0 ]; then echo "ok  $2"; else echo "WRONG  $2"; bad=1; fi; }
r=0; while read -r f; do bash -n "$f" || r=1; done < <(find . -name '*.sh' -not -path '*/build/*'); say $r "scripts can be read"
! grep -qE 'android\.permission\.(INTERNET|QUERY_ALL_PACKAGES"[^>]*maxSdk)' AndroidManifest.xml radio/AndroidManifest.xml; say $? "no internet permission"
grep -q 'canRetrieveWindowContent="false"' res/xml/gestures.xml; say $? "the service cannot read the screen"
r=0; while read -r p; do grep -q "$p" AGENTS.md || { echo "  $p is not in the table of permissions in AGENTS.md"; r=1; }; done < <(grep -ohE 'uses-permission[^>]*android\.permission\.[A-Z_]+' AndroidManifest.xml | grep -oE '[A-Z_]+$' | sort -u); say $r "every permission is explained"
python3 -I tests/notes.py | tail -20; say "${PIPESTATUS[0]}" "notes"
tests/pc/run.sh | tail -2; say "${PIPESTATUS[0]}" "sums and units"
tools/format.sh check; say $? "shape of the code"
exit $bad
