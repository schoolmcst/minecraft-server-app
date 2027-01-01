#!/usr/bin/env python3
"""Tests only. Gets mods from Modrinth for the picture test: speedmods.py <folder> <name>... Prints them the way Fabric wants them (fabric.addMods).
A name with "shader:" in front of it is a shader pack."""
import json, os, sys, urllib.parse, urllib.request

AGENT = {'User-Agent': 'schoolmcst/oxygen-tests (github.com/schoolmcst/minecraft-server-app)'}
here = os.path.dirname(os.path.abspath(__file__))
MC = dict(l.strip().split('=', 1) for l in open(f'{here}/../client/gradle.properties') if '=' in l)['minecraft_version']
to = sys.argv[1]
os.makedirs(to, exist_ok=True)


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=60).read()


def newest(name):
    q = urllib.parse.urlencode({'loaders': '["fabric"]', 'game_versions': json.dumps([MC])})
    if name.startswith('shader:'):
        name, q = name[7:], 'loaders=%5B%22iris%22%5D'
    found = json.loads(get(f'https://api.modrinth.com/v2/project/{name}/version?{q}'))
    if not found:  # like worlds/Modrinth.close: made for an earlier version of the same year
        found = [v for v in json.loads(get(f'https://api.modrinth.com/v2/project/{name}/version?loaders=%5B%22fabric%22%5D')) if any(g.startswith(MC.split('.')[0] + '.') for g in v['game_versions'])]
    return found[0]


want = {}
for n in sys.argv[2:]:
    v = newest(n)
    want.setdefault(v['project_id'], v)
    for d in v['dependencies']:  # one that needs another one in a certain version gets that
        if d['dependency_type'] == 'required' and d.get('version_id'):
            want[d['project_id']] = json.loads(get('https://api.modrinth.com/v2/version/' + d['version_id']))
files = []
for v in want.values():
    f = next((f for f in v['files'] if f['primary']), v['files'][0])
    files.append(os.path.join(to, f['filename'].replace(' ', '_')))
    open(files[-1], 'wb').write(get(f['url']))
print(':'.join(files))
