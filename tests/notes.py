#!/usr/bin/env python3
"""Are the notes for agents short, complete and true? On the PC, under a second:  python3 -I tests/notes.py
The limits are what an agent reads before it has done anything (AGENTS.md) or opens on the way (docs/)."""
import glob, os, re, sys
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); bad = []
CORE, SUBJECT = 10_000, 14_000   # bytes

def read(p): return open(p, encoding='utf-8').read()
def globs(text):   # the "paths" at the top of a file in docs/: Claude Code loads it when one of them is opened
    m = re.match(r'---\n(.*?)\n---\n', text, re.S); return re.findall(r'^\s*-\s*"([^"]+)"', m[1], re.M) if m else []

def look(root, name, code):
    def wrong(s): bad.append(f'{name}: {s}')
    core = read(f'{root}/AGENTS.md'); size = len(core.encode())
    if size > CORE: wrong(f'AGENTS.md has {size} bytes, at most {CORE}. Move what belongs to one subject into docs/')
    total, seen = size, set(); docs = sorted(glob.glob(f'{root}/docs/*.md'))
    if not os.path.isdir(f'{root}/.claude/rules'): wrong('.claude/rules is missing (a link to ../docs)')
    for p in docs:
        t = read(p); n = 'docs/' + os.path.basename(p); b = len(t.encode()); total += b
        if b > SUBJECT: wrong(f'{n} has {b} bytes, at most {SUBJECT}. Split it, or take out what is no longer true')
        if n not in core: wrong(f'{n} is not in the table of AGENTS.md: nobody will find it')
        if not globs(t) and os.path.basename(p) not in FREE: wrong(f'{n} does not say which files it belongs to (paths)')
        for g in globs(t):
            hit = glob.glob(f'{root}/{g}', recursive=True); seen |= {os.path.relpath(h, root) for h in hit}
            if not hit: wrong(f'{n}: nothing matches "{g}"')
    for n in re.findall(r'(?:glass-home/)?docs/[\w-]+\.md', core):
        if not os.path.exists(f'{root}/{n}'): wrong(f'AGENTS.md names {n}, which does not exist')
    if code:   # every source file has a subject, every test is described
        for p in glob.glob(f'{root}/src/**/*.java', recursive=True):
            if os.path.relpath(p, root) not in seen: wrong(f'{os.path.basename(p)} belongs to no subject: add it to "paths" in docs/ and to the table')
        told = ''.join(map(read, docs)) + core
        for p in glob.glob(f'{root}/tests/*.sh') + glob.glob(f'{root}/tests/*.py'):
            b = os.path.basename(p)
            if b not in told and not re.search(rf'on_phone\.sh[^`]*\b{re.escape(b[:-3])}\b', told) and b not in HELPERS: wrong(f'tests/{b} is described nowhere')
    # names of files that are no longer there
    for p in [f'{root}/AGENTS.md', f'{root}/README.md', f'{root}/DESIGN.md', f'{root}/CONTRIBUTING.md', f'{root}/PRIVACY.md', *docs]:
        for q in re.findall(r'`([^`\n]+)`', read(p)):
            for w in re.findall(r'(?:\./|\.\./)?[\w./-]+\.(?:sh|py|java|txt|md)\b', q):
                b = os.path.basename(w)
                if b in ELSEWHERE or '*' in q or '<' in q and b.startswith('.'): continue
                if b not in FILES: wrong(f'{os.path.basename(p)} names {w}, which does not exist')
    print(f'{name}: always read {size} bytes, in {len(docs)} subjects {total - size} more')

HELPERS = {'launch.py'}   # parts of others
FREE = {'files.md', 'phones.md'}   # belong to everything
ELSEWHERE = {'layout.txt'}
FILES = {f for d, s, l in os.walk(HERE) if '/.git' not in d for f in l}
look(HERE, 'HilariOS', True)
print('\n'.join('WRONG  ' + b for b in bad) or 'ok  short, complete, no dead names'); sys.exit(bool(bad))
