#!/usr/bin/env python3
"""Tests only. Gets mods from Modrinth for the picture test: speedmods.py <folder> <name>... Prints them the way Fabric wants them (fabric.addMods).
A name with "shader:" in front of it is a shader pack; @best stands for all of launcher/src/Best.java."""
import json, os, re, sys, urllib.parse, urllib.request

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
    return json.loads(get(f'https://api.modrinth.com/v2/project/{name}/version?{q}'))[0]


names = []
for n in sys.argv[2:]:
    names += re.findall(r'new Pick\("(\w{8})"', open(f'{here}/../launcher/src/Best.java', encoding='utf-8').read()) if n == '@best' else [n]
want, todo = {}, [newest(n) for n in names]
while todo:
    v = todo.pop(0)
    if v['project_id'] in want or v['project_id'] == 'P7dR8mSH':  # the test has Fabric API already
        continue
    want[v['project_id']] = v
    for d in v['dependencies']:
        if d['dependency_type'] == 'required' and d.get('version_id'):  # one that needs another one in a certain version gets that
            want.pop(d['project_id'], None)
            todo.insert(0, json.loads(get('https://api.modrinth.com/v2/version/' + d['version_id'])))
        elif d['dependency_type'] == 'required' and d.get('project_id') and '@best' in sys.argv and d['project_id'] != 'P7dR8mSH':
            todo.append(newest(d['project_id']))
files = []
for v in want.values():
    f = next((f for f in v['files'] if f['primary']), v['files'][0])
    files.append(os.path.join(to, f['filename'].replace(' ', '_')))
    open(files[-1], 'wb').write(get(f['url']))
print(':'.join(files))
