#!/usr/bin/env bash
# What needs no phone: sums and units of the search. A second or two.
set -e; cd "$(dirname "$0")"; o=$(mktemp -d); trap 'rm -rf "${o:?}"' EXIT; javac -nowarn --release 17 -d "$o" ../../src/io/github/mehdii000/hilarios/Sums.java SumsTest.java; java -cp "$o" io.github.mehdii000.hilarios.SumsTest
