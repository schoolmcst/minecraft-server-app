#!/usr/bin/env python3
"""Tests only: starts a version out of a .minecraft folder the way the Minecraft Launcher does, under a made-up offline name.
   ministart.py <.minecraft> <version name> <assets folder> [extra java options...]"""
import hashlib, json, os, subprocess, sys, urllib.request

mc, vid, assets, extra = os.path.abspath(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4:]


def get(url, path, sha1=None):
    if os.path.exists(path) and (sha1 is None or hashlib.sha1(open(path, 'rb').read()).hexdigest() == sha1):
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'oxygen-tests'})).read()
    if sha1 and hashlib.sha1(data).hexdigest() != sha1:
        raise SystemExit('damaged: ' + url)
    open(path, 'wb').write(data)
    return path


own = json.load(open(f'{mc}/versions/{vid}/{vid}.json'))
base = own['inheritsFrom']
manifest = json.load(open(get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', '/tmp/manifest.json')))
entry = next(v for v in manifest['versions'] if v['id'] == base)
game = json.load(open(get(entry['url'], f'{mc}/versions/{base}/{base}.json', entry['sha1'])))


def allowed(rules):
    ok = not rules
    for r in rules or []:
        if 'os' not in r or r['os'].get('name') in (None, 'linux'):
            ok = r['action'] == 'allow'
    return ok


cp, seen = [], set()
for lib in own['libraries'] + game['libraries']:
    if not allowed(lib.get('rules')):
        continue
    p = lib['name'].split(':')
    key = (p[0], p[1], p[3] if len(p) > 3 else '')
    if key in seen:
        continue
    seen.add(key)
    art = lib.get('downloads', {}).get('artifact')
    rel = art['path'] if art else f"{p[0].replace('.', '/')}/{p[1]}/{p[2]}/{p[1]}-{p[2]}{'-' + p[3] if len(p) > 3 else ''}.jar"
    cp.append(get(art['url'] if art else lib['url'] + rel, f'{mc}/libraries/{rel}', art and art['sha1']))
c = game['downloads']['client']
cp.append(get(c['url'], f'{mc}/versions/{base}/{base}.jar', c['sha1']))
index = next(f[:-5] for f in sorted(os.listdir(assets + '/indexes')) if f.endswith('.json') and base in f) if any(base in f for f in os.listdir(assets + '/indexes')) else game['assetIndex']['id']
jvm = [a for a in own['arguments']['jvm'] if isinstance(a, str)]
cmd = ['java', *extra, *jvm, '-Drenderpearl.vulkan.allowcpudevice=true', '-Xmx3G', '-cp', ':'.join(cp), own['mainClass'],
       '--username', 'Player0', '--version', vid, '--gameDir', mc, '--assetsDir', assets, '--assetIndex', index, '--uuid', '0' * 32, '--accessToken', '0', '--userType', 'legacy', '--versionType', 'release',
       '--width', '1280', '--height', '720']
print(len(cp), 'libraries, assets', index, flush=True)
sys.exit(subprocess.call(cmd, cwd=mc))
