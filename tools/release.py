#!/usr/bin/env python3
"""Puts a release together: release.py <to folder> <folder with client jars> <folder with the launcher jar>"""
import hashlib, json, os, re, shutil, sys

to, clients, launcher = sys.argv[1:4]
here = os.path.dirname(os.path.abspath(__file__))
os.makedirs(to, exist_ok=True)
props = dict(l.strip().split('=', 1) for l in open(f'{here}/../client/gradle.properties') if '=' in l and not l.startswith('#'))
version, mc = props['version'], props['minecraft_version']
sha = lambda p: hashlib.sha256(open(p, 'rb').read()).hexdigest()
old = json.load(open(f'{to}/version.json')) if os.path.exists(f'{to}/version.json') else {}
name = f'oxygen-client-{version}-mc{mc}.jar'
lv = re.search(r'VERSION = "([^"]+)"', open(f'{here}/../launcher/src/Kit.java').read()).group(1)


def out_already(was, version, file):
    """What is out stays as it is until its number is a new one, so that work on one part can wait while the other goes out."""
    return was.get('version') == version and os.path.exists(f'{to}/{file}') and sha(f'{to}/{file}') == was.get('sha256')


if not out_already(old.get('clients', {}).get(mc, {}), version, name):
    for f in os.listdir(to):
        if re.match(r'oxygen-client-.*-mc' + re.escape(mc) + r'\.jar$', f):
            os.remove(f'{to}/{f}')
    made = [p for p in (f'{clients}/{name}', f'{clients}/oxygen-client-{version}.jar') if os.path.exists(p)]
    shutil.copy(made[0], f'{to}/{name}')
if not out_already(old.get('launcher', {}), lv, 'oxygen-launcher.jar'):
    shutil.copy(f'{launcher}/oxygen-launcher.jar', f'{to}/oxygen-launcher.jar')
notes = [l[2:].strip() for l in open(f'{here}/../NOTES.md') if l.startswith('- ')]
out = {'launcher': {'version': lv, 'file': 'oxygen-launcher.jar', 'sha256': sha(f'{to}/oxygen-launcher.jar')},
       'clients': {**old.get('clients', {}), mc: {'version': version, 'file': name, 'sha256': sha(f'{to}/{name}')}}, 'notes': notes}
# OXYGEN's app ID at Microsoft. Without it the launcher doesn't offer its own sign-in and uses the Minecraft Launcher.
if os.path.exists(f'{here}/../launcher/signin.txt'):
    out['signin'] = open(f'{here}/../launcher/signin.txt').read().strip()
json.dump(out, open(f'{to}/version.json', 'w'), indent=2)
print(json.dumps(out, indent=2))
