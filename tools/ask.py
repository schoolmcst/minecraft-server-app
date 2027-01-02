#!/usr/bin/env python3
"""Not a test. Looks things up on a machine that has the whole internet, because the place where OXYGEN is written hasn't.
Runs with "[ask]" in the commit message; everything it writes into the folder is shared on the branch oxygen-look.
      ask.py <folder for the answers>"""
import hashlib, concurrent.futures, io, json, os, re, shutil, subprocess, sys, time, urllib.parse, urllib.request, zipfile

OUT = os.path.abspath(sys.argv[1])
os.makedirs(OUT, exist_ok=True)
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import runtime

AGENT = {'User-Agent': 'schoolmcst/oxygen-tests (github.com/schoolmcst/minecraft-server-app)'}


def get(url, tries=4):
    for n in range(tries):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=60).read()
        except urllib.error.HTTPError as e:
            if e.code in (404, 400, 403, 410) or n == tries - 1:
                raise
        except OSError:
            if n == tries - 1:
                raise
        time.sleep(3 * (n + 1))


def js(url):
    return json.loads(get(url))


def save(name, what):
    with open(os.path.join(OUT, name), 'w', encoding='utf-8') as f:
        f.write(what if isinstance(what, str) else json.dumps(what, indent=1))


pool = concurrent.futures.ThreadPoolExecutor(8)


def broken():
    """How ModernFix is told not to complain about missing mods, and which speed mods we don't know yet."""
    out = []
    for mc in ('1.16.5', '1.18.2', '1.19.2', '1.20.1'):
        v = js(f'https://api.modrinth.com/v2/project/modernfix/version?loaders=%5B%22forge%22%5D&game_versions=%5B%22{mc}%22%5D')[0]
        z = zipfile.ZipFile(io.BytesIO(get(v['files'][0]['url'])))
        out.append(f"== {mc} {v['files'][0]['filename']}")
        for n in z.namelist():
            b = z.read(n) if n.endswith(('.class', '.json', '.properties')) else b''
            for m in set(re.findall(rb'[\w.]*(?:warn|lazydfu|LazyDFU|perf_mod)[\w.]*', b)):
                out.append(f'   {n}: {m.decode()}')
    save('modernfix.txt', '\n'.join(out))
    out = []
    for slug, l, mc in (('lazydfu', 'forge', '1.18.2'), ('patcher', 'forge', '1.8.9'), ('dynamic-fps', 'forge', '26.4.1'), ('clumps', 'forge', '26.4.1'), ('ai-improvements', 'forge', '26.4.1')):
        try:
            for v in js(f'https://api.modrinth.com/v2/project/{slug}/version?loaders=%5B%22{l}%22%5D&game_versions=%5B%22{mc}%22%5D')[:3]:
                out.append(f"{slug} {l} {mc}: {v['version_number']} {v['version_type']} {v['date_published'][:10]} {[(d['project_id'], d['dependency_type']) for d in v['dependencies']]} {v['files'][0]['filename']} {v['files'][0]['size']}")
        except Exception as e:
            out.append(f'{slug}: {e!r}')
    # what else there is for the newest Forge, by downloads
    for mc in ('26.4.1', '1.21.1', '1.8.9', '1.12.2'):
        f = urllib.parse.quote(f'[["project_type:mod"],["categories:optimization"],["categories:forge"],["versions:{mc}"]]')
        for h in js(f'https://api.modrinth.com/v2/search?limit=25&index=downloads&facets={f}')['hits']:
            out.append(f"   forge {mc}: {h['slug']} {h['downloads']} client {h['client_side']} server {h['server_side']}: {h['description'][:110]}")
    save('more-speed.txt', '\n'.join(out))


class Far(io.RawIOBase):
    """A file on the internet of which only the needed parts are read."""
    def __init__(self, url, size):
        self.url, self.size, self.at = url, size, 0

    def seekable(self):
        return True

    def readable(self):
        return True

    def seek(self, n, how=0):
        self.at = n if how == 0 else self.at + n if how == 1 else self.size + n
        return self.at

    def tell(self):
        return self.at

    def readinto(self, room):
        end = min(self.size, self.at + len(room))
        if end <= self.at:
            return 0
        b = urllib.request.urlopen(urllib.request.Request(self.url, headers={**AGENT, 'Range': f'bytes={self.at}-{end - 1}'}), timeout=60).read()
        room[:len(b)] = b
        self.at += len(b)
        return len(b)


def protocols():
    """Which number every Minecraft version tells a server (launcher/res/versions.txt), and how shaders and texture packs look at Modrinth."""
    known = {}
    for v in js('https://raw.githubusercontent.com/PrismarineJS/minecraft-data/master/data/pc/common/protocolVersions.json'):
        known[v['minecraftVersion']] = v['version']

    def one(v):
        g = js(v['url'])
        c = g['downloads']['client']
        try:
            z = zipfile.ZipFile(io.BufferedReader(Far(c['url'], c['size']), 1 << 16))
            j = json.loads(z.read('version.json'))
            return v['id'], j['protocol_version'], j.get('pack_version')
        except KeyError:
            return v['id'], None, None

    out = []
    for i, p, w in pool.map(one, [v for v in js('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')['versions'] if v['type'] == 'release']):
        out.append(f'{i} {p if p is not None else known.get(i)} {json.dumps(w).replace(" ", "")}' + ('' if p is None or known.get(i) in (None, p) else f'   # the other list says {known.get(i)}') + ('' if p is not None else '   # not from the game itself'))
    save('protocols.txt', '\n'.join(out))
    for kind in ('shader', 'resourcepack'):
        f = urllib.parse.quote(f'[["project_type:{kind}"],["versions:26.4.1"]]')
        r = js(f'https://api.modrinth.com/v2/search?limit=6&index=downloads&facets={f}')
        save(f'{kind}.json', r)
        h = r['hits'][0]
        save(f'{kind}-versions.json', js(f"https://api.modrinth.com/v2/project/{h['project_id']}/version")[:3])
    save('categories.json', [c for c in js('https://api.modrinth.com/v2/tag/category') if c['project_type'] in ('shader', 'resourcepack')])


def skins():
    """Which of Minecraft's servers tell who has a name, and in which form (cosmetics/Skins.java). Dinnerbone and jeb_ make the game."""
    out = []

    def ask(what, url):
        try:
            r = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Java-http-client/25'}), timeout=30)
            b, code = r.read(), r.status
        except urllib.error.HTTPError as e:
            b, code = e.read(), e.code
        except OSError as e:
            b, code = repr(e).encode(), 0
        out.append(f'{what}: {code}, {len(b)} bytes, {b[:120] if b[:4] != bytes([137, 80, 78, 71]) else "a PNG"}')
        return b if code == 200 else None
    for name in ('jeb_', 'Dinnerbone', 'nobody_has_this1'):
        ids = []
        for host in ('https://api.minecraftservices.com/minecraft/profile/lookup/name/', 'https://api.mojang.com/users/profiles/minecraft/', 'https://api.mojang.com/minecraft/profile/lookup/name/'):
            b = ask(host + name, host + name)
            if b:
                ids.append(json.loads(b)['id'])
        out.append(f'   all the same: {len(set(ids)) == 1}, {len(ids)} answers')
        if ids:
            b = ask('profile', 'https://sessionserver.mojang.com/session/minecraft/profile/' + ids[0])
            if b:
                import base64
                t = json.loads(base64.b64decode(next(p['value'] for p in json.loads(b)['properties'] if p['name'] == 'textures')))['textures']
                out.append(f"   {sorted(t)} {t.get('SKIN', {}).get('metadata')} {t.get('SKIN', {}).get('url', '')[:38]}")
                if 'SKIN' in t:
                    ask('skin', t['SKIN']['url'].replace('http://', 'https://'))
    save('skins.txt', '\n'.join(out))


def darkroom():
    """Whether the Java that Minecraft brings along has what the photo mode draws pictures with, on Windows too, and whether it can."""
    newest = next(v for v in js('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')['versions'] if v['type'] == 'release')
    component = js(newest['url'])['javaVersion']['component']
    out = [f"{newest['id']}: {component}"]
    for where in ('windows-x64', 'windows-arm64', 'mac-os-arm64', 'linux'):
        entry = js(runtime.ALL)[where].get(component)
        if not entry:
            out.append(f'{where}: none')
            continue
        files = js(entry[0]['manifest']['url'])['files']
        release = next((f['downloads']['raw']['url'] for n, f in files.items() if n.endswith('release') and f['type'] == 'file'), None)
        modules = re.search(r'MODULES="([^"]*)"', get(release).decode()).group(1) if release else ''
        out.append(f"{where}: {entry[0]['version']['name']}, java.desktop {'java.desktop' in modules}, " + ', '.join(sorted(n.split('/')[-1] for n in files if re.search(r'(awt|fontmanager|freetype|javajpeg|mlib|lcms)[^/]*\.(dll|so|dylib)$', n))))
    java = '/tmp/mojang'
    runtime.fetch(java, component)
    here = os.path.dirname(os.path.abspath(__file__)) + '/../client/src/main/'
    os.makedirs('/tmp/try', exist_ok=True)
    with open('/tmp/try/Try.java', 'w') as f:
        f.write("""import io.github.schoolmcst.oxygen.photo.Darkroom;
import java.awt.image.BufferedImage;
public class Try {
  public static void main(String[] a) throws Exception {
    System.setProperty("java.awt.headless", "true");
    BufferedImage i = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 1080; y++) for (int x = 0; x < 1920; x++) i.setRGB(x, y, x * 255 / 1920 << 16 | y * 255 / 1080 << 8 | 120);
    for (Darkroom.Frame f : Darkroom.Frame.values()) {
      long t = System.nanoTime();
      BufferedImage o = Darkroom.make(i, new Darkroom.Order(Darkroom.Tone.values()[f.ordinal()], Darkroom.Cut.WHOLE, 0.5f, f, "Back at base", "Jan 1, 2027", "2027"), 0);
      javax.imageio.ImageIO.write(o, "png", new java.io.File(a[0] + "/" + f + ".png"));
      System.out.println(System.getProperty("java.version") + " " + f + " " + o.getWidth() + "x" + o.getHeight() + " " + (System.nanoTime() - t) / 1000000 + " ms");
    }
  }
}""")
    subprocess.run([os.environ['JAVA_HOME_21_X64'] + '/bin/javac', '--release', '21', '-d', '/tmp/try/out', '-sourcepath', here + 'java', '/tmp/try/Try.java'], check=True)
    r = subprocess.run([java + '/bin/java', '-cp', '/tmp/try/out:' + here + 'resources', 'Try', OUT], capture_output=True, text=True)
    save('darkroom.txt', '\n'.join(out) + '\n' + r.stdout + r.stderr)
    print('\n'.join(out) + '\n' + r.stdout + r.stderr)


def forge12():
    """What Forge's installer for 1.12.2 says, and which of its files can be had."""
    v = '1.12.2-14.23.5.2859'
    data = get(f'https://maven.minecraftforge.net/net/minecraftforge/forge/{v}/forge-{v}-installer.jar')
    z = zipfile.ZipFile(io.BytesIO(data))
    out, prof = [], json.loads(z.read('install_profile.json'))
    libs = prof.get('libraries', []) + json.loads(z.read(prof.get('json', '/version.json').lstrip('/')))['libraries']
    for l in {l['name']: l for l in libs}.values():
        u = l.get('downloads', {}).get('artifact', {}).get('url')
        if not u:
            continue
        t = time.time()
        try:
            got = get(u)
            ok = hashlib.sha1(got).hexdigest() == l['downloads']['artifact'].get('sha1')
            say = f"{len(got)} bytes, {'right' if ok else 'WRONG'}"
        except Exception as e:
            say = repr(e)
        out.append(f"{l['name']} {u} {say} {time.time() - t:.1f} s")
    os.makedirs('/tmp/f12/to', exist_ok=True)
    open('/tmp/f12/i.jar', 'wb').write(data)
    open('/tmp/f12/to/launcher_profiles.json', 'w').write('{"profiles":{}}')
    runtime.fetch('/tmp/f12/java', 'jre-legacy')
    r = subprocess.run(['/tmp/f12/java/bin/java', '-Djava.awt.headless=true', '-Djava.net.useSystemProxies=true', '-jar', '/tmp/f12/i.jar', '--installClient', '/tmp/f12/to'], cwd='/tmp/f12/to', capture_output=True, text=True, timeout=900)
    save('forge12.txt', '\n'.join(out) + f'\n\nended with {r.returncode}\n' + r.stdout + r.stderr)
    print('\n'.join(out) + f'\n\nended with {r.returncode}\n' + r.stdout[-5000:] + r.stderr[-3000:])


def loved():
    """What people like best on Modrinth among the mods that only change the client, and how e4mc (friends join a world) works."""
    seen, out = set(), []
    for index in ('follows', 'downloads'):
        for off in (0, 100, 200):
            facets = json.dumps([['project_type:mod'], ['client_side:required', 'client_side:optional'], ['server_side:unsupported', 'server_side:optional'], ['versions:26.4.1']])
            for h in js('https://api.modrinth.com/v2/search?' + urllib.parse.urlencode({'limit': 100, 'offset': off, 'index': index, 'facets': facets}))['hits']:
                if h['slug'] in seen:
                    continue
                seen.add(h['slug'])
                out.append((h['follows'], h['downloads'], h['slug'], h['title'], h['description'][:150], ','.join(c for c in h['categories'] if c not in ('fabric', 'forge', 'neoforge', 'quilt')), h['client_side'], h['server_side']))
    out.sort(reverse=True)
    save('loved.txt', '\n'.join(' | '.join(str(x) for x in o) for o in out))
    say = []
    for slug in ('e4mc', 'simple-voice-chat', 'essential', 'world-host', 'lambdynamiclights'):
        for l in ('fabric', 'paper'):
            try:
                for v in js(f'https://api.modrinth.com/v2/project/{slug}/version?loaders=%5B%22{l}%22%5D&game_versions=%5B%2226.4.1%22%5D')[:3]:
                    say.append(f"{slug} {l} {v['version_number']} {v['version_type']} {v['date_published'][:10]} {v['game_versions'][-4:]} {v['files'][0]['filename']} {v['files'][0]['size']} {[(d['project_id'], d['dependency_type']) for d in v['dependencies']]}")
            except Exception as e:
                say.append(f'{slug} {l}: {e!r}')
        try:
            q = js(f'https://api.modrinth.com/v2/project/{slug}')
            say.append(f"{slug}: {q['license']} {q['source_url']} {q['downloads']} {q['followers']}")
        except Exception as e:
            say.append(f'{slug}: {e!r}')
    vs = js('https://api.modrinth.com/v2/project/e4mc/version')
    for v in vs[:12]:
        say.append(f"e4mc {v['version_number']} {v['loaders']} {v['game_versions']} {v['date_published'][:10]} {v['files'][0]['filename']} {v['files'][0]['size']}")
    v = next(v for v in vs if 'fabric' in v['loaders'])
    z = zipfile.ZipFile(io.BytesIO(get(v['files'][0]['url'])))
    say += [f'{i.file_size:9} {i.filename}' for i in z.infolist()]
    say.append(z.read('fabric.mod.json').decode())
    save('e4mc.txt', '\n'.join(say))
    src = js('https://api.modrinth.com/v2/project/e4mc')['source_url']
    for url, name in ((src, 'e4mc-src'), ('https://github.com/vgskye/quiclime', 'quiclime-src')):
        r = subprocess.run(['git', 'clone', '-q', '--depth', '1', url, '/tmp/' + name], capture_output=True, text=True)
        print(url, r.returncode, r.stderr[-300:])
        for d, dirs, fs in os.walk('/tmp/' + name):
            dirs[:] = [x for x in dirs if x != '.git']
            for f in fs:
                if f.endswith(('.java', '.kt', '.json', '.md', '.rs', '.gradle', '.kts', '.properties', '.toml')) or 'LICENSE' in f:
                    to = os.path.join(OUT, name, os.path.relpath(os.path.join(d, f), '/tmp/' + name))
                    os.makedirs(os.path.dirname(to), exist_ok=True)
                    shutil.copy(os.path.join(d, f), to)
    print('\n'.join(say)[:6000])


def post():
    """What goes into and out of the game's own post effect shaders, by name. Only names and types are written down, not the shaders."""
    m = js('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')
    v = js(next(x['url'] for x in m['versions'] if x['id'] == '26.4.1'))
    z = zipfile.ZipFile(io.BytesIO(get(v['downloads']['client']['url'])))
    out = []
    for n in sorted(z.namelist()):
        if re.search(r'shaders/(post/|core/(screentriangle|blit_screen|glint)|include/(fullscreen|globals|dynamictransforms))', n) and not n.endswith('/'):
            t = z.read(n).decode()
            out.append('== ' + n)
            out += [l.strip() for l in t.split('\n') if re.match(r'\s*(#version|#include|#moj_import|#extension|(layout.*)?(in|out|uniform)\b|layout|(float|int|vec[234]|mat4|bool|ivec[234]) \w+;)', l)]
            out.append('   uses ' + ' '.join(sorted(set(re.findall(r'gl_\w+', t)))))
        if re.search(r'post_effect/.*json$', n):
            j = json.loads(z.read(n))
            out.append(f"== {n}: targets {json.dumps(j.get('targets'))}")
            for p in j['passes']:
                out.append('   ' + json.dumps({k: (v if k != 'uniforms' else {b: [(u['name'], u['type']) for u in us] for b, us in v.items()}) for k, v in p.items()}))
    save('post.txt', '\n'.join(out))


def tunnel():
    """e4mc used as a library for "play together": its fingerprint, and how it gets its own network code. And which of the best mods there are for the newest Minecraft."""
    v = js('https://api.modrinth.com/v2/project/e4mc/version/6.2.3-fabric-modern')
    save('version.json', v)
    b = get(v['files'][0]['url'])
    print(v['files'][0]['hashes']['sha512'] == hashlib.sha512(b).hexdigest(), len(b))
    shutil.rmtree('/tmp/e4mc', ignore_errors=True)
    zipfile.ZipFile(io.BytesIO(b)).extractall('/tmp/e4mc/jar')
    inner = [f'/tmp/e4mc/jar/META-INF/jars/{n}' for n in os.listdir('/tmp/e4mc/jar/META-INF/jars')]
    out = []
    for name in ('folk.sisby.kaleido.lib.quiltconfig.api.values.TrackedValue', 'link.e4mc.shadow.dirs.Util', 'io.netty.incubator.codec.quic.Quic', 'io.netty.incubator.codec.quic.Quiche', 'link.e4mc.Agnos', 'link.e4mc.QuiclimeSession', 'link.e4mc.Config'):
        r = subprocess.run(['javap', '-p', '-cp', ':'.join(['/tmp/e4mc/jar'] + inner), name], capture_output=True, text=True, cwd='/tmp')
        out.append(r.stdout + r.stderr)
    save('classes.txt', '\n'.join(out))
    r = subprocess.run(['git', 'clone', '-q', '--depth', '1', 'https://github.com/vgskye/netty-incubator-codec-quic', '/tmp/quic-src'], capture_output=True, text=True)
    print(r.returncode, r.stderr[-300:])
    for d, dirs, fs in os.walk('/tmp/quic-src'):
        for f in fs:
            if f in ('Quic.java', 'Quiche.java', 'README.md', 'LICENSE.txt') or f.endswith('.java') and b'e4mc' in open(os.path.join(d, f), 'rb').read():
                to = os.path.join(OUT, 'quic-src', os.path.relpath(os.path.join(d, f), '/tmp/quic-src'))
                os.makedirs(os.path.dirname(to), exist_ok=True)
                shutil.copy(os.path.join(d, f), to)
    best = '''lambdynamiclights distanthorizons sound-physics-remastered ambientsounds presence-footsteps fallingleaves visuality particle-rain continuity not-enough-animations first-person-model wavey-capes
    jade jei rei litematica flashback replaymod controlify simple-voice-chat xaeros-minimap xaeros-minimap-fair xaeros-world-map journeymap do-a-barrel-roll hold-my-items sounds inventory-profiles-next smooth-swapping
    chat-animation enchantment-descriptions pick-up-notifier effective make_bubbles_pop cool-rain subtle-effects euphoria-patches better-clouds betterf3 zoomify okzoomer bobby capes skinlayers3d appleskin mouse-tweaks
    freecam entitytexturefeatures entity-model-features more-culling physicsmod eating-animation blur-plus dynamic-crosshair shulkerboxtooltip travelersbackpack waystones naturescompass explorerscompass comforts tectonic terralith
    camerapture exposure immersive-paintings supplementaries farmers-delight create-fabric create bettercombat beautify-refabricated ambient-environment cull-less-leaves 3dskinlayers sodium-extra veinminer fallingtree
    treeharvester right-click-harvest carry-on easy-anvils easy-magic universal-graves gravestone-mod corpse you-re-in-grave-danger dungeons-and-taverns yungs-better-dungeons'''.split()
    ids = {}
    for p in js('https://api.modrinth.com/v2/projects?' + urllib.parse.urlencode({'ids': json.dumps(best)})):
        ids[p['id']] = p
    found = {}
    some = list(ids)
    for i in range(0, len(some), 40):
        facets = json.dumps([[f'project_id:{x}' for x in some[i:i + 40]], ['versions:26.4.1'], ['categories:fabric']])
        for h in js('https://api.modrinth.com/v2/search?' + urllib.parse.urlencode({'limit': 100, 'facets': facets}))['hits']:
            found[h['project_id']] = h
    rows = []
    for i, p in ids.items():
        h = found.get(i)
        more = ''
        if h:
            vs = js(f'https://api.modrinth.com/v2/project/{i}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%2226.4.1%22%5D')
            x = vs[0] if vs else None
            more = f"{x['version_type']} {x['files'][0]['size'] >> 10} KB needs {[d['project_id'] for d in x['dependencies'] if d['dependency_type'] == 'required']}" if x else '?'
        rows.append((p['followers'], f"{p['followers']:6} {p['slug']:28} {i} {'YES' if h else 'no '} {p['client_side']}/{p['server_side']} pics {len(p['gallery'])} {'F' if h and h.get('featured_gallery') else '-'} {more} | {p['title']} | {p['description'][:110]}"))
    rows.sort(reverse=True)
    save('best.txt', '\n'.join(r for _, r in rows))
    if found:
        save('hit.json', next(iter(found.values())))


def eggs():
    """Which of the recommended mods puts a Christmas tree onto your head: what their files and classes say about holidays."""
    here = os.path.dirname(os.path.abspath(__file__))
    r = subprocess.run([sys.executable, os.path.join(here, 'speedmods.py'), '/tmp/mods', '@best'], capture_output=True, text=True)
    out = [r.stderr[-500:]]
    word = re.compile(rb'(?i)[\w$./ -]{0,60}(?:christmas|xmas|santa|festive|holiday|december|DECEMBER|new.?year|orbit|easter.?egg|april|party.?hat|birthday)[\w$./ -]{0,60}')

    def look(name, data, deep=0):
        z = zipfile.ZipFile(io.BytesIO(data))
        for n in z.namelist():
            b = z.read(n)
            if n.endswith('.jar') and deep < 2:
                look(name + ' > ' + os.path.basename(n), b, deep + 1)
                continue
            if word.search(n.encode()):
                out.append(f'{name}: {n}')
            if n.endswith(('.class', '.json', '.toml')) and len(b) < 400000:
                hits = {m.decode(errors='replace').strip() for m in word.findall(b)}
                if hits:
                    out.append(f'{name}: {n}: ' + ' | '.join(sorted(hits)[:6]))
    for f in sorted(r.stdout.strip().split(':')):
        look(os.path.basename(f), open(f, 'rb').read())
    save('eggs.txt', '\n'.join(out))
    print('\n'.join(out)[:9000])


def shots():
    """The launcher's page of the best mods with the real Modrinth, and its sets for real."""
    here = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher')
    env = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
    java = next(v for k, v in sorted(env.items(), reverse=True) if re.match(r'JAVA_HOME_2\d', k))
    env['PATH'] = java + '/bin:' + env['PATH']
    run = lambda *c: print((r := subprocess.run(c, capture_output=True, text=True, env=env, timeout=900)).returncode, (r.stdout + r.stderr)[-6000:])
    run('sudo', 'apt-get', 'update', '-q')
    run('sudo', 'apt-get', 'install', '-y', '-q', 'xvfb')
    run('bash', os.path.join(here, 'build.sh'))
    os.makedirs('/tmp/shots/mc', exist_ok=True)
    open('/tmp/shots/mc/launcher_profiles.json', 'w').write('{"profiles": {}}')
    classes = os.path.join(here, 'build', 'classes')
    run('javac', '-cp', classes, '-d', '/tmp/shots', os.path.join(here, 'test', 'Shots.java'))
    run('xvfb-run', '-a', '-s', '-screen 0 1400x900x24', 'java', '-Doxygen.home=/tmp/shots/home', '-Doxygen.minecraft=/tmp/shots/mc', '-Doxygen.user=/tmp/shots/user', '-Doxygen.noopen=true',
        '-Doxygen.noupdate=true', '-cp', classes + ':/tmp/shots', 'Shots', OUT)


def voice():
    """Voice chat on your own server: which versions of Simple Voice Chat there are, its settings and channels, how playit makes an address for it, and which Paper there is."""
    v = js('https://api.modrinth.com/v2/project/9eGKb6K1/version?loaders=%5B%22paper%22,%22bukkit%22%5D')
    save('voice-paper.txt', '\n'.join(f"{x['version_number']} {x['version_type']} {x['date_published'][:10]} {x['loaders']} {x['game_versions']} {[f['filename'] for f in x['files']]} {x['files'][0]['size']}" for x in v[:40]))
    v = js('https://api.modrinth.com/v2/project/9eGKb6K1/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%2226.4.1%22%5D')
    save('voice-fabric.json', v[:2])
    save('paper.json', js('https://fill.papermc.io/v3/projects/paper'))
    for mc in ('26.4.1', '26.4', '26.3'):
        try:
            save(f'paper-{mc}.json', js(f'https://fill.papermc.io/v3/projects/paper/versions/{mc}/builds')[:2])
        except Exception as e:
            print(mc, e)
    for name, url in (('svc', 'https://github.com/henkelmax/simple-voice-chat'), ('playit', 'https://github.com/playit-cloud/playit-agent')):
        r = subprocess.run(['git', 'clone', '-q', '--depth', '1', url, '/tmp/' + name], capture_output=True, text=True)
        print(name, r.returncode, r.stderr[-300:])
    want = {'svc': ('ServerConfig.java', 'plugin.yml', 'paper-plugin.yml', 'NetManager.java', 'PluginChannels.java', 'ServerVoiceEvents.java', 'RequestSecretPacket.java', 'SecretPacket.java', 'README.md', 'CommonCompatibilityManager.java', 'FabricNetManager.java', 'ClientVoicechatConnection.java', 'InitializationData.java', 'VoicechatSocketImpl.java', 'VoiceChatBukkit.java', 'Voicechat.java', 'gradle.properties'),
            'playit': ('api.rs', 'README.md')}
    for name, files in want.items():
        listing = []
        for d, dirs, fs in os.walk('/tmp/' + name):
            if '.git' in d.split(os.sep):
                continue
            for f in fs:
                rel = os.path.relpath(os.path.join(d, f), '/tmp/' + name)
                listing.append(rel)
                if f in files:
                    to = os.path.join(OUT, name, rel)
                    os.makedirs(os.path.dirname(to), exist_ok=True)
                    shutil.copy(os.path.join(d, f), to)
        save(name + '-files.txt', '\n'.join(sorted(listing)))


def newer():
    """Games that are newer than the server: what lets them in, and what the anti-cheat knows about them."""
    out = []
    for slug in ('viaversion', 'viabackwards', 'grimac', 'simple-voice-chat', 'viafabricplus'):
        for l in (['paper'], ['fabric']):
            vs = js(f'https://api.modrinth.com/v2/project/{slug}/version?loaders=' + urllib.parse.quote(json.dumps(l)))
            out.append(f'== {slug} {l} {len(vs)}')
            for x in vs[:7]:
                out.append(f"  {x['id']} {x['version_number']} {x['version_type']} {x['date_published'][:16]} {x['game_versions'][-6:]} {x['files'][0]['filename']} {x['files'][0]['size']} deps {[(d['project_id'], d['dependency_type']) for d in x['dependencies']]}")
                if x['changelog'] and slug != 'simple-voice-chat':
                    out.append('      ' + ' / '.join(x['changelog'].split('\n'))[:500])
    save('newer.txt', '\n'.join(out))
    print('\n'.join(out)[:6000])
    for name, url, files in (('via', 'https://github.com/ViaVersion/ViaVersion', ('config.yml', 'README.md', 'BukkitViaConfig.java', 'plugin.yml', 'paper-plugin.yml')),
                             ('grim', 'https://github.com/GrimAnticheat/Grim', ('config/en.yml', 'en.yml', 'README.md'))):
        r = subprocess.run(['git', 'clone', '-q', '--depth', '1', url, '/tmp/' + name], capture_output=True, text=True)
        print(name, r.returncode, r.stderr[-300:])
        for d, dirs, fs in os.walk('/tmp/' + name):
            for f in fs:
                if f in files:
                    to = os.path.join(OUT, name, os.path.relpath(os.path.join(d, f), '/tmp/' + name))
                    os.makedirs(os.path.dirname(to), exist_ok=True)
                    shutil.copy(os.path.join(d, f), to)


def doors():
    """How the playit plugin makes the address for voice chat, where ViaVersion's finished versions are, and what the voice chat writes into the log."""
    def grep(root, words, name, around=6):
        out = []
        for d, dirs, fs in os.walk(root):
            if '.git' in d.split(os.sep):
                continue
            for f in fs:
                if not f.endswith(('.java', '.rs', '.kt', '.json', '.yml', '.md', '.properties')):
                    continue
                t = open(os.path.join(d, f), encoding='utf-8', errors='replace').read().split('\n')
                hits = [i for i, l in enumerate(t) if any(w in l for w in words)]
                shown = -1
                for i in hits[:12]:
                    if i <= shown:
                        continue
                    a, b = max(0, i - around), min(len(t), i + around + 1)
                    out.append(f'=== {os.path.relpath(os.path.join(d, f), root)}:{a + 1}')
                    out += [l[:220] for l in t[a:b]]
                    shown = b
        save(name, '\n'.join(out))
    for name, url in (('pp', 'https://github.com/playit-cloud/playit-minecraft-plugin'), ('svc', 'https://github.com/henkelmax/simple-voice-chat')):
        r = subprocess.run(['git', 'clone', '-q', '--depth', '1', url, '/tmp/' + name], capture_output=True, text=True)
        print(name, r.returncode, r.stderr[-300:])
    grep('/tmp/pp', ['voice-chat', 'VoiceChat', 'voice_host', 'tunnels/create', 'allow_user_create'], 'playit-plugin.txt')
    grep('/tmp/svc', ['LOGGER.info('], 'svc-log.txt', 1)
    grep('/tmp/svc', ['VoiceHostEvent', 'BukkitVoicechatService', 'interface VoicechatPlugin', 'interface EventRegistration'], 'svc-api.txt', 8)
    for n in ('NetManager.java', 'FabricNetManager.java', 'Server.java', 'LegacyCompatibility.java'):
        r = subprocess.run(['find', '/tmp/svc', '-name', n], capture_output=True, text=True)
        for f in r.stdout.split():
            to = os.path.join(OUT, 'svc', os.path.relpath(f, '/tmp/svc'))
            os.makedirs(os.path.dirname(to), exist_ok=True)
            shutil.copy(f, to)
    for name in ('ViaVersion', 'ViaBackwards', 'SimpleVoiceChat', 'GrimAnticheat'):
        try:
            v = get(f'https://hangar.papermc.io/api/v1/projects/{name}/latestrelease').decode().strip()
            print(name, v)
            save(f'hangar-{name}.json', js(f'https://hangar.papermc.io/api/v1/projects/{name}/versions/{v}'))
        except Exception as e:
            print(name, 'hangar', e)
    out = []
    for slug, mc in (('viaversion', '26.4.1'), ('viaversion', '26.3'), ('grimac', '26.3'), ('grimac', '26.4.1'), ('9eGKb6K1', '26.3')):
        b = get(f'https://api.modrinth.com/v2/project/{slug}/version?include_changelog=false&loaders=%5B%22paper%22%5D&game_versions=%5B%22{mc}%22%5D')
        vs = json.loads(b)
        out.append(f'== {slug} {mc}: {len(vs)} in {len(b)} bytes')
        out += [f"  {x['id']} {x['version_number']} {x['version_type']} {x['date_published'][:10]} {x['files'][0]['filename']} {x['files'][0]['size']} {x['game_versions'][-3:]} {len(x.get('changelog') or '')}" for x in vs[:3] + [x for x in vs if x['version_type'] == 'release'][:3]]
    save('small.txt', '\n'.join(out))
    print('\n'.join(out))


def agents():
    """Whether older versions of the playit program cope with a voice chat address, what number 26.4.1 has for ViaVersion, and when Geyser needs ViaVersion."""
    def sh(*a, cwd=None):
        r = subprocess.run(a, capture_output=True, text=True, cwd=cwd)
        return (r.stdout + r.stderr).strip()
    out = []
    print(sh('git', 'clone', '-q', 'https://github.com/playit-cloud/playit-agent', '/tmp/pa'))
    tags = sh('git', 'tag', '--sort=creatordate', cwd='/tmp/pa').split('\n')
    out.append('tags: ' + ' '.join(tags[-25:]))
    for tag in tags[-25:] + ['HEAD']:
        files = [f for f in sh('git', 'ls-tree', '-r', '--name-only', tag, cwd='/tmp/pa').split('\n') if f.endswith('api.rs')]
        for f in files:
            t = sh('git', 'show', f'{tag}:{f}', cwd='/tmp/pa')
            for name in ('AgentTunnelV1', 'AgentPendingTunnelV1', 'AgentTunnel'):
                m = re.search(r'pub struct ' + name + r' \{(.*?)\n\}', t, re.S)
                if m:
                    types = [l.strip() for l in m.group(1).split('\n') if 'type' in l]
                    out.append(f'{tag} {f} {name}: {types}')
            m = re.search(r'pub enum TunnelType \{(.*?)\n\}', t, re.S)
            if m:
                out.append(f'{tag} {f} TunnelType: ' + ' '.join(re.findall(r'rename = "([^"]+)"', m.group(1))))
    rel = json.loads(get('https://api.github.com/repos/playit-cloud/playit-agent/releases?per_page=12'))
    out += [f"release {x['tag_name']} {x['published_at'][:10]} pre={x['prerelease']} {[a['name'] for a in x['assets'] if 'd-' in a['name'] or 'linux' in a['name']][:6]}" for x in rel]
    # how the program uses the address types
    out.append(sh('grep', '-rn', '-i', 'tunnel_type', '/tmp/pa/packages', '--include=*.rs')[:6000])
    save('playit-agent.txt', '\n'.join(out))

    print(sh('git', 'clone', '-q', '--depth', '1', 'https://github.com/ViaVersion/ViaVersion', '/tmp/via'))
    t = sh('grep', '-rn', 'v26_\\|v1_21_11 \\|SubVersionRange(', '/tmp/via/api/src/main/java/com/viaversion/viaversion/api/protocol/version/ProtocolVersion.java')
    save('via-versions.txt', t[:6000])
    print(t[:3000])
    print(sh('git', 'clone', '-q', '--depth', '1', 'https://github.com/GeyserMC/Geyser', '/tmp/geyser'))
    save('geyser-via.txt', sh('grep', '-rn', '-i', 'viaversion', '/tmp/geyser/bootstrap/spigot/src', '/tmp/geyser/core/src/main/resources/languages', '/tmp/geyser/core/src/main/java', '--include=*.java', '--include=en_us.properties', '--include=en_US.properties')[:9000])
    save('geyser-protocol.txt', sh('grep', '-rn', 'protocol-codec\\|protocol = \\|mcprotocollib', '/tmp/geyser/gradle/libs.versions.toml'))


def paper():
    """Builds the server plugin (branch main) against the real Paper and against our stand-ins: both have to come out the same. Then lets it run in MockBukkit."""
    import filecmp, glob
    out = []
    def say(*a):
        print(*a)
        out.append(' '.join(str(x) for x in a))
    def sh(cmd, cwd=None):
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, cwd=cwd)
        return r.returncode, (r.stdout + r.stderr).strip()
    jdk = os.environ.get('JAVA_HOME_25_X64') or os.environ.get('JAVA_HOME_21_X64')
    say('java', jdk)
    os.environ['JAVA_HOME'] = jdk
    os.environ['PATH'] = jdk + '/bin:' + os.environ['PATH']
    meta = get('https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/maven-metadata.xml').decode()
    versions = re.findall('<version>([^<]+)</version>', meta)
    say('paper-api versions:', versions[-12:])
    say(sh('git clone -q --depth 1 -b main https://github.com/schoolmcst/minecraft-server-app /tmp/server-app'))
    here = '/tmp/server-app/plugin'

    def lib(name, deps):
        d = '/tmp/pl-' + name
        os.makedirs(d, exist_ok=True)
        body = ''.join(f'<dependency><groupId>{g}</groupId><artifactId>{a}</artifactId><version>{v}</version></dependency>' for g, a, v in deps)
        open(d + '/pom.xml', 'w').write('<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>x</groupId><artifactId>x</artifactId><version>1</version>'
            '<repositories><repository><id>papermc</id><url>https://repo.papermc.io/repository/maven-public/</url></repository></repositories><dependencies>' + body + '</dependencies></project>')
        code, o = sh('mvn -q -B dependency:copy-dependencies -DoutputDirectory=lib', d)
        jars = sorted(glob.glob(d + '/lib/*.jar'))
        say(name, 'mvn', code, len(jars), 'jars', o[-600:])
        return ':'.join(jars)

    for want in ('26.3', '26.4.1'):
        fit = [v for v in versions if v.startswith(want + '.build')]
        if not fit:
            say(want, 'no paper-api')
            continue
        v = fit[-1]
        say(want, '->', v)
        cp = lib(want, [('io.papermc.paper', 'paper-api', v)])
        sh(f'rm -rf /tmp/b1 /tmp/b2 /tmp/st; mkdir -p /tmp/b1 /tmp/b2 /tmp/st')
        say('stand-ins', sh(f"javac -nowarn -d /tmp/st $(find {here}/stubs -name '*.java')"))
        say('against stand-ins', sh(f"javac -nowarn -proc:none -cp /tmp/st -d /tmp/b1 $(find {here}/src -name '*.java')"))
        say('against Paper', sh(f"javac -nowarn -proc:none -cp {cp} -d /tmp/b2 $(find {here}/src -name '*.java')"))
        a = sorted(os.listdir('/tmp/b1/xraywatch')) if os.path.isdir('/tmp/b1/xraywatch') else []
        b = sorted(os.listdir('/tmp/b2/xraywatch')) if os.path.isdir('/tmp/b2/xraywatch') else []
        other = [f for f in a if f not in b or not filecmp.cmp(f'/tmp/b1/xraywatch/{f}', f'/tmp/b2/xraywatch/{f}', shallow=False)]
        say(want, 'classes', len(a), len(b), 'different:', other)
        for f in other:
            for d in ('b1', 'b2'):
                sh(f"javap -c -p -cp /tmp/{d} 'xraywatch.{f[:-6]}' > /tmp/{d}.txt")
            say(sh('diff /tmp/b1.txt /tmp/b2.txt')[1][:3000])

    # MockBukkit: the real API with a pretend server
    try:
        listing = get('https://repo1.maven.org/maven2/org/mockbukkit/mockbukkit/').decode()
        kinds = re.findall(r'href="(mockbukkit-v[^"/]+)/"', listing)
        say('mockbukkit', kinds)
        key = lambda k: [int(x) for x in re.findall(r'\d+', k)]
        for kind in sorted(kinds, key=key)[::-1][:2]:
            m = get(f'https://repo1.maven.org/maven2/org/mockbukkit/mockbukkit/{kind}/maven-metadata.xml').decode()
            mv = re.findall('<version>([^<]+)</version>', m)[-1]
            api = [v for v in versions if v.startswith(kind.split('-v')[1] + '.build')]
            cp = lib(kind, [('org.mockbukkit.mockbukkit', kind, mv), ('io.papermc.paper', 'paper-api', api[-1] if api else versions[-1])])
            sh('rm -rf /tmp/m /tmp/ms; mkdir -p /tmp/m /tmp/ms/xraywatch')
            sh(f"cp {here}/src/xraywatch/*.java {here}/test/mock/MockRun.java /tmp/ms/xraywatch/ && sed -i 's/public final class XrayWatch/public class XrayWatch/' /tmp/ms/xraywatch/XrayWatch.java")
            say(kind, mv, 'compile', sh(f"javac -nowarn -proc:none -cp {cp} -d /tmp/m /tmp/ms/xraywatch/*.java"))
            sh(f'cp {here}/src/plugin.yml /tmp/m/')
            code, o = sh(f'timeout 120 java -cp /tmp/m:{cp} xraywatch.MockRun')
            say(kind, 'run', code, o[-6000:])
    except Exception as e:
        say('mockbukkit', repr(e))
    save('paper.txt', '\n'.join(out))


ADDONS = r"""
import java.nio.file.*; import java.util.*;
public class AddonsReal {
  public static void main(String[] a) throws Exception {
    Kit.loadSettings(); Kit.set("server.type", a[0]); Files.writeString(Kit.versionFile(), a[1]);
    Kit.Progress p = (t, f) -> { };
    System.out.println("== " + a[0] + " " + a[1]);
    System.out.println("  " + Addon.syncNewer(p)); System.out.println("  " + Voice.sync(p));
    Files.createDirectories(Addon.folder());
    try (var s = Files.list(Addon.folder())) { s.sorted().forEach(f -> System.out.println("  " + f.getFileName() + " " + f.toFile().length())); }
    System.out.println("  again: " + Addon.syncNewer(p) + " " + Voice.sync(p) + ", voice " + Voice.ADDON.number() + ", newer " + Addon.NEWER.number());
    Voice.writeSettings("talk-fox.gl.at.ply.gg:40123"); System.out.println("  " + Voice.settings() + ": " + Files.readString(Voice.settings()).replace("\n", " | "));
  }
}
"""
CONFIG = r"""
import de.maxhenkel.configbuilder.ConfigBuilder; import de.maxhenkel.configbuilder.entry.ConfigEntry; import java.nio.file.*;
public class ConfigReal {
  public static class C { ConfigEntry<Integer> port; ConfigEntry<String> host; ConfigEntry<Double> far; public C(ConfigBuilder b) { b.header("Voice chat server config"); port = b.integerEntry("port", 1, -1, 65535, "The port"); far = b.doubleEntry("max_voice_distance", 48D, 1D, 1000000D, "How far"); host = b.stringEntry("voice_host", "", "The host"); } }
  public static void main(String[] a) throws Exception {
    for (int i = 0; i < 2; i++) { C c = ConfigBuilder.builder(C::new).path(Path.of(a[0])).build(); System.out.println("voice chat reads: port " + c.port.get() + ", host " + c.host.get() + ", distance " + c.far.get()); Thread.sleep(500); }
    System.out.println(Files.readString(Path.of(a[0])).replace("\n", " | "));
  }
}
"""


def addons():
    """The server app's own code for voice chat and newer games, with the real Modrinth; and whether voice chat understands the settings file the app writes."""
    import glob
    out = []
    def say(*a):
        print(*a)
        out.append(' '.join(str(x) for x in a))
    def sh(cmd, cwd=None):
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, cwd=cwd)
        return (r.stdout + r.stderr).strip()
    jdk = os.environ.get('JAVA_HOME_25_X64') or os.environ.get('JAVA_HOME_21_X64')
    os.environ['JAVA_HOME'] = jdk
    os.environ['PATH'] = jdk + '/bin:' + os.environ['PATH']
    say(sh('git clone -q --depth 1 -b main https://github.com/schoolmcst/minecraft-server-app /tmp/server-app && git -C /tmp/server-app log --oneline -1'))
    os.makedirs('/tmp/ar', exist_ok=True)
    open('/tmp/ar/AddonsReal.java', 'w').write(ADDONS)
    say(sh('javac --release 21 -d /tmp/ac /tmp/server-app/src/*.java /tmp/ar/AddonsReal.java'))
    for kind, mc in (('paper', '26.3'), ('paper', '26.2'), ('paper', '26.4.1'), ('paper', '1.21.11'), ('fabric', '26.4.1'), ('fabric', '26.3')):
        d = f'/tmp/as-{kind}-{mc}'
        os.makedirs(d + '/home', exist_ok=True)
        os.makedirs(d + '/server', exist_ok=True)
        say(sh(f'java -Djava.awt.headless=true -Dkit.home={d}/home -Dkit.dir={d}/server -cp /tmp/ac AddonsReal {kind} {mc}'))
        for j in sorted(glob.glob(d + '/server/plugins/*.jar')):
            say('   ', os.path.basename(j), ' '.join(sh(f'unzip -p {j} {f}').replace('\n', ' / ')[:700] for f in ('plugin.yml', 'paper-plugin.yml')))
    d = '/tmp/as-paper-26.3/server/plugins'
    jar = (glob.glob(d + '/voicechat-bukkit*.jar') or [''])[0]
    names = [n for n in sh(f'unzip -Z1 {jar}').split('\n') if n.endswith('/ConfigBuilder.class')]
    say('config builder', names)
    if names:
        pack = names[0][:-len('/ConfigBuilder.class')].replace('/', '.')
        open('/tmp/ar/ConfigReal.java', 'w').write(CONFIG.replace('de.maxhenkel.configbuilder', pack))
        say(sh(f'javac -cp {jar} -d /tmp/cc /tmp/ar/ConfigReal.java'))
        say(sh(f'java -cp /tmp/cc:{jar} ConfigReal {d}/voicechat/voicechat-server.properties'))
    save('addons.txt', '\n'.join(out))


if len(sys.argv) > 2:
    globals()[sys.argv[2]]()
    sys.exit()

# ---------------------------------------------------------------- Minecraft itself
manifest = js('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')
releases = [v for v in manifest['versions'] if v['type'] == 'release']
games = dict(zip([v['id'] for v in releases], pool.map(lambda v: js(v['url']), releases)))
save('minecraft.txt', '\n'.join(f"{i:9} java {g.get('javaVersion')} new-style {'arguments' in g} client {g['downloads']['client']['size'] >> 20} MB defaults {json.dumps(g.get('arguments', {}).get('default-user-jvm'))}" for i, g in games.items()))

# ---------------------------------------------------------------- Forge and NeoForge
promos = js('https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json')
save('forge-promotions.json', promos)
meta = get('https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml').decode()
forge = re.findall(r'<version>([^<]+)</version>', meta)
save('forge-versions.txt', '\n'.join(forge))
for n in ('neoforge', 'forge'):
    try:
        save(f'neoforge-versions-{n}.json', js(f'https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/{n}'))
    except Exception as e:
        save(f'neoforge-versions-{n}.json', str(e))
neo = js('https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge')['versions']

# ---------------------------------------------------------------- which speed mods there are
MODS = '''sodium iris lithium ferrite-core immediatelyfast entityculling modernfix modernfix-mvus krypton krypton-reno krypton-foxified moreculling badoptimizations
better-block-entities ebe scalablelux starlight starlight-forge starlight-neoforge phosphor lazydfu dfu-but-lazy c2me-fabric c2me-neoforge noisium noisiumforked fast-noise faster-random threadtweak smoothboot-fabric
smooth-boot dynamic-fps memoryleakfix embeddium rubidium magnesium oculus radium canary radium-reforged saturn clumps ksyxis language-reload remove-reloading-screen fastquit
vintagefix celeritas celeritas-dynamic-lights foamfix betterfps ai-improvements fastload spark nvidium sodium-extra reeses-sodium-options indium sodium-options-api
hydrogen cull-leaves cull-less-leaves enhancedblockentities fps-reducer patcher angelica hodgepodge optifine optifabric optigui archaicfix alternate-current servercore very-many-players
fabric-api cloth-config architectury-api modmenu moonrise-opt lmd structure-layout-optimizer async structure-essentials get-it-together-drops immersive-optimization ferritecore
bobby exordium particle-core particlecore moreculling ixeris renderscale packet-fixer connector connectorextras forgified-fabric-api unimixins mixinbootstrap mixinbooter'''.split()


def project(slug):
    try:
        p = js(f'https://api.modrinth.com/v2/project/{slug}')
        files = js(f'https://api.modrinth.com/v2/project/{slug}/version')
    except Exception as e:
        return slug, None, str(e)
    best = {}
    for v in files:  # newest first
        for l in v['loaders']:
            for g in v['game_versions']:
                if g not in games:
                    continue
                k = f'{l} {g}'
                rank = {'release': 0, 'beta': 1, 'alpha': 2}[v['version_type']]
                if k not in best or rank < best[k][0]:
                    best[k] = (rank, v['version_number'], v['version_type'], v['date_published'][:10], [(d['project_id'], d['dependency_type']) for d in v['dependencies']])
    return slug, {k: p.get(k) for k in ('id', 'title', 'downloads', 'client_side', 'server_side', 'project_type', 'license', 'status', 'updated')}, best


order = {v['id']: i for i, v in enumerate(releases)}
lines, everything = [], {}
for slug, p, best in pool.map(project, dict.fromkeys(MODS)):
    if p is None:
        lines.append(f'{slug}: {best}')
        continue
    everything[slug] = {'project': p, 'best': best}
    lines.append(f"\n{slug} [{p['id']}] \"{p['title']}\" {p['downloads']} downloads, {p['license']['id']}, client {p['client_side']} server {p['server_side']}")
    by = {}
    for k in best:
        l, g = k.split(' ', 1)
        by.setdefault(l, []).append(g)
    for l, gs in by.items():
        gs.sort(key=order.get)
        lines.append(f"   {l}: " + ' '.join(g + ('' if best[f'{l} {g}'][2] == 'release' else '~' + best[f'{l} {g}'][2]) for g in gs))
        needs = sorted({d[0] for g in gs for d in best[f'{l} {g}'][4] if d[1] == 'required'})
        clash = sorted({d[0] for g in gs for d in best[f'{l} {g}'][4] if d[1] == 'incompatible'})
        if needs or clash:
            lines.append(f'      needs {needs} clashes {clash}')
save('speed-mods.txt', '\n'.join(lines))
save('speed-mods.json', everything)
ids = sorted({d[0] for e in everything.values() for b in e['best'].values() for d in b[4] if d[0]})
save('names.json', {p['id']: p['slug'] for i in range(0, len(ids), 80) for p in js('https://api.modrinth.com/v2/projects?ids=' + urllib.parse.quote(json.dumps(ids[i:i + 80])))})

# ---------------------------------------------------------------- modpacks
facets = urllib.parse.quote('[["project_type:modpack"]]')
packs = js(f'https://api.modrinth.com/v2/search?limit=60&index=downloads&facets={facets}')
save('packs.json', packs)
first = packs['hits'][0]
save('pack-project.json', js('https://api.modrinth.com/v2/project/' + first['project_id']))
save('pack-versions.json', js('https://api.modrinth.com/v2/project/' + first['project_id'] + '/version')[:3])
sizes = []
for h in packs['hits'][:25]:
    try:
        v = js('https://api.modrinth.com/v2/project/' + h['project_id'] + '/version')[0]
        f = next((x for x in v['files'] if x['primary']), v['files'][0])
        z = zipfile.ZipFile(io.BytesIO(get(f['url'])))
        i = json.loads(z.read('modrinth.index.json'))
        hosts = {}
        for x in i['files']:
            for u in x['downloads']:
                hosts[u.split('/')[2]] = hosts.get(u.split('/')[2], 0) + 1
        env = {}
        for x in i['files']:
            e = json.dumps(x.get('env'))
            env[e] = env.get(e, 0) + 1
        sizes.append(f"{h['slug']}: {i['dependencies']} {len(i['files'])} files, {sum(x['fileSize'] for x in i['files']) >> 20} MB, pack {f['size'] >> 20} MB, {hosts}, {env}, folders {sorted({n.split('/')[0] + '/' + n.split('/')[1] for n in z.namelist() if n.count('/') > 0 and not n.endswith('/')})[:14]}, icon {h['icon_url']}")
    except Exception as e:
        sizes.append(f"{h['slug']}: {e!r}")
save('packs.txt', '\n'.join(sizes))

# ---------------------------------------------------------------- the installers
work = '/tmp/ask'
os.makedirs(work, exist_ok=True)


def java(component):
    d = f'{work}/java/{component}'
    if not os.path.exists(d + '/bin/java'):
        runtime.fetch(d, component)
    return d + '/bin/java'


def newest_forge(mc):
    v = promos['promos'].get(mc + '-recommended') or promos['promos'].get(mc + '-latest')
    return next((f for f in forge if f == f'{mc}-{v}' or f.startswith(f'{mc}-{v}-')), None) if v else None


def newest_neo(mc):
    p = mc.split('.')
    want = (p + ['0'])[1:3] if p[0] == '1' else (p + ['0', '0'])[:3]
    fit = [v for v in neo if re.fullmatch(r'[\d.]+(-beta)?', v) and v.split('-')[0].split('.')[:len(want)] == want and len(v.split('-')[0].split('.')) == (3 if p[0] == '1' else 4)]
    return ([v for v in fit if 'beta' not in v] or fit or [None])[-1]


def installer(kind, mc):
    v = newest_forge(mc) if kind == 'forge' else newest_neo(mc)
    if not v:
        return f'{kind} {mc}: none'
    url = (f'https://maven.minecraftforge.net/net/minecraftforge/forge/{v}/forge-{v}-installer.jar' if kind == 'forge'
           else f'https://maven.neoforged.net/releases/net/neoforged/neoforge/{v}/neoforge-{v}-installer.jar')
    say = [f'\n===== {kind} {mc}: {v}', url]
    try:
        data = get(url)
        for s in ('.sha1', '.sha256'):
            try:
                say.append(f'{s}: {get(url + s).decode()[:80]}')
            except Exception as e:
                say.append(f'{s}: {e}')
        z = zipfile.ZipFile(io.BytesIO(data))
        jar = f'{work}/{kind}-{mc}.jar'
        open(jar, 'wb').write(data)
        prof = json.loads(z.read('install_profile.json'))
        save(f'installer-{kind}-{mc}-profile.json', prof)
        say.append(f"{len(data) >> 10} KB, keys {list(prof)}, spec {prof.get('spec')}, json {prof.get('json')}, {len(prof.get('processors', []))} processors")
        if 'versionInfo' in prof:
            return '\n'.join(say)
        save(f'installer-{kind}-{mc}-version.json', json.loads(z.read(prof.get('json', '/version.json').lstrip('/'))))
        for comp in dict.fromkeys([games[mc].get('javaVersion', {}).get('component', 'jre-legacy'), 'java-runtime-epsilon']):
            to = f'{work}/to-{kind}-{mc}-{comp}'
            os.makedirs(to)
            open(to + '/launcher_profiles.json', 'w').write('{"profiles":{}}')
            for flag in ('--installClient',) if kind == 'forge' else ('--install-client', '--installClient'):
                t = time.time()
                r = subprocess.run([java(comp), '-Djava.awt.headless=true', '-jar', jar, flag, to], cwd=to, capture_output=True, text=True, timeout=900)
                out = r.stdout + r.stderr
                made = [os.path.relpath(os.path.join(d, f), to) for d, _, fs in os.walk(to) for f in fs]
                say.append(f'--- Java {comp} {flag}: ended with {r.returncode} after {time.time() - t:.0f} s, {len(made)} files, {sum(os.path.getsize(os.path.join(to, m)) for m in made) >> 20} MB; versions: {[m for m in made if m.startswith("versions")]}')
                say.append(out[:500] + '\n ... \n' + out[-900:])
                if r.returncode == 0:
                    save(f'installer-{kind}-{mc}-{comp}.log', out)
                    save(f'installer-{kind}-{mc}-{comp}-files.txt', '\n'.join(sorted(made)))
                    break
            shutil.rmtree(to, ignore_errors=True)
    except Exception as e:
        say.append(repr(e))
    return '\n'.join(say)


for c in ('jre-legacy', 'java-runtime-gamma', 'java-runtime-delta', 'java-runtime-epsilon'):
    java(c)
want = [('forge', m) for m in ('26.4.1', '26.4', '26.1.2', '1.21.11', '1.21.1', '1.20.1', '1.19.2', '1.18.2', '1.16.5', '1.12.2', '1.10.2', '1.8.9', '1.7.10', '1.6.4')] + [('neoforge', m) for m in ('26.4.1', '26.3', '1.21.11', '1.21.1', '1.20.4', '1.20.2')]
with concurrent.futures.ThreadPoolExecutor(3) as three:
    save('installers.txt', '\n'.join(three.map(lambda w: installer(*w), want)))
print(open(os.path.join(OUT, 'installers.txt')).read()[-6000:])
